package dociq_backend.domain.model;

import dociq_backend.domain.enums.JobStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Pure JUnit 5 tests for Job's state machine.
 *
 * WHY no Spring context:
 *   Job is a plain Java object (entity fields + methods).
 *   Its state transitions are pure logic — no DB, no HTTP, no injected beans.
 *   Loading Spring here would add 5-15 seconds of startup for zero benefit.
 *
 * WHY @Nested:
 *   Groups related tests visually. When you run this class, the output reads:
 *     JobTest > Factory method > creates job with correct defaults ✓
 *     JobTest > Happy path transitions > PENDING → RUNNING ✓
 *   Much easier to scan than a flat list of 10+ test names.
 *
 * WHY AssertJ over JUnit assertions:
 *   assertThat(job.getStatus()).isEqualTo(RUNNING)   ← reads like English
 *   assertEquals(RUNNING, job.getStatus())            ← args are backwards to read
 *   AssertJ also gives better error messages on failure.
 */
class JobTest {

    // Reusable test fixture — a minimal Document stub.
    // Job only stores a reference to Document; it never calls methods on it.
    // So a bare-bones Document with just an ID is enough.
    private Document testDocument;

    @BeforeEach
    void setUp() {
        testDocument = Document.builder()
                .id(java.util.UUID.randomUUID())
                .userId(java.util.UUID.randomUUID())
                .originalFilename("test.pdf")
                .storedFilename("abc.pdf")
                .filePath("/tmp/abc.pdf")
                .fileSizeBytes(1024L)
                .mimeType("application/pdf")
                .status("UPLOADED")
                .domain("GENERAL")
                .build();
    }

    // ─── Helper: creates a fresh PENDING job for each test ───────────────
    private Job createPendingJob(int maxAttempts) {
        return Job.createForDocument(testDocument, maxAttempts);
    }

    // ─── Helper: creates a job already in RUNNING state ──────────────────
    private Job createRunningJob(int maxAttempts) {
        Job job = createPendingJob(maxAttempts);
        job.markRunning();
        return job;
    }

    // ─── Helper: creates a job already in FAILED state ───────────────────
    private Job createFailedJob(int maxAttempts) {
        Job job = createRunningJob(maxAttempts);
        job.markFailed("some error");
        return job;
    }

    @Nested
    @DisplayName("Factory method: createForDocument")
    class FactoryMethod {

        @Test
        @DisplayName("creates job with PENDING status and zero attempts")
        void createsWithCorrectDefaults() {
            Job job = createPendingJob(3);

            // WHY we test this: the factory method enforces business rules.
            // If someone later uses Job.builder() directly and forgets to set
            // status=PENDING or attemptCount=0, the state machine breaks.
            assertThat(job.getStatus()).isEqualTo(JobStatus.PENDING);
            assertThat(job.getAttemptCount()).isZero();
            assertThat(job.getMaxAttempts()).isEqualTo(3);
            assertThat(job.getDocument()).isEqualTo(testDocument);
        }
    }

    @Nested
    @DisplayName("Happy path transitions")
    class HappyPath {

        @Test
        @DisplayName("PENDING → RUNNING: sets status, increments attempt, records startedAt")
        void pendingToRunning() {
            Job job = createPendingJob(3);

            job.markRunning();

            assertThat(job.getStatus()).isEqualTo(JobStatus.RUNNING);
            assertThat(job.getAttemptCount()).isEqualTo(1);
            assertThat(job.getStartedAt()).isNotNull();
        }

        @Test
        @DisplayName("RUNNING → COMPLETED: sets status, records completedAt, clears error")
        void runningToCompleted() {
            Job job = createRunningJob(3);

            job.markCompleted();

            assertThat(job.getStatus()).isEqualTo(JobStatus.COMPLETED);
            assertThat(job.getCompletedAt()).isNotNull();
            assertThat(job.getErrorMessage()).isNull();
        }

        @Test
        @DisplayName("RUNNING → FAILED: sets status and stores error message")
        void runningToFailed() {
            Job job = createRunningJob(3);

            job.markFailed("Tika parse error");

            assertThat(job.getStatus()).isEqualTo(JobStatus.FAILED);
            assertThat(job.getErrorMessage()).isEqualTo("Tika parse error");
        }

        @Test
        @DisplayName("FAILED → PENDING (retry): resets status and clears error")
        void failedToPendingRetry() {
            Job job = createFailedJob(3);

            // attemptCount is 1 (from markRunning), maxAttempts is 3
            // so canRetry() returns true
            job.markRetry();

            assertThat(job.getStatus()).isEqualTo(JobStatus.PENDING);
            assertThat(job.getErrorMessage()).isNull();
        }
    }

    @Nested
    @DisplayName("Illegal state transitions")
    class IllegalTransitions {

        // WHY we test these: the state machine must REFUSE invalid transitions.
        // Without these guards, a bug could skip RUNNING and go straight to COMPLETED,
        // or complete a job that already failed. The throws are the safety net.

        @Test
        @DisplayName("cannot complete a PENDING job (must run first)")
        void cannotCompletePending() {
            Job job = createPendingJob(3);

            assertThatThrownBy(() -> job.markCompleted())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("expected status RUNNING");
        }

        @Test
        @DisplayName("cannot fail a PENDING job (must run first)")
        void cannotFailPending() {
            Job job = createPendingJob(3);

            assertThatThrownBy(() -> job.markFailed("oops"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("expected status RUNNING");
        }

        @Test
        @DisplayName("cannot run an already RUNNING job")
        void cannotRunRunning() {
            Job job = createRunningJob(3);

            assertThatThrownBy(() -> job.markRunning())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("expected status PENDING");
        }

        @Test
        @DisplayName("cannot retry a RUNNING job (must fail first)")
        void cannotRetryRunning() {
            Job job = createRunningJob(3);

            assertThatThrownBy(() -> job.markRetry())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("expected status FAILED");
        }

        @Test
        @DisplayName("cannot run a COMPLETED job")
        void cannotRunCompleted() {
            Job job = createRunningJob(3);
            job.markCompleted();

            assertThatThrownBy(() -> job.markRunning())
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    @DisplayName("Retry logic")
    class RetryLogic {

        @Test
        @DisplayName("canRetry returns true when attempts remain")
        void canRetryWhenAttemptsRemain() {
            Job job = createFailedJob(3); // attemptCount=1, max=3

            assertThat(job.canRetry()).isTrue();
        }

        @Test
        @DisplayName("canRetry returns false when all attempts exhausted")
        void cannotRetryWhenExhausted() {
            Job job = createPendingJob(1);  // only 1 attempt allowed
            job.markRunning();              // attemptCount becomes 1
            job.markFailed("error");        // now FAILED with 1/1 attempts

            assertThat(job.canRetry()).isFalse();
        }

        @Test
        @DisplayName("markRetry throws when no retries left")
        void markRetryThrowsWhenExhausted() {
            Job job = createPendingJob(1);
            job.markRunning();
            job.markFailed("error");

            assertThatThrownBy(() -> job.markRetry())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("cannot be retried");
        }

        @Test
        @DisplayName("full retry cycle: PENDING → RUNNING → FAILED → PENDING → RUNNING → COMPLETED")
        void fullRetryCycle() {
            Job job = createPendingJob(3);

            // First attempt fails
            job.markRunning();
            assertThat(job.getAttemptCount()).isEqualTo(1);
            job.markFailed("timeout");

            // Retry
            job.markRetry();
            assertThat(job.getStatus()).isEqualTo(JobStatus.PENDING);

            // Second attempt succeeds
            job.markRunning();
            assertThat(job.getAttemptCount()).isEqualTo(2);
            job.markCompleted();

            assertThat(job.getStatus()).isEqualTo(JobStatus.COMPLETED);
        }
    }

    @Nested
    @DisplayName("Error message handling")
    class ErrorMessages {

        @Test
        @DisplayName("truncates error messages longer than 1000 characters")
        void truncatesLongErrorMessages() {
            Job job = createRunningJob(3);
            String longMessage = "x".repeat(2000);

            job.markFailed(longMessage);

            assertThat(job.getErrorMessage()).hasSize(1000);
        }

        @Test
        @DisplayName("null error message defaults to 'Unknown error'")
        void nullErrorDefaultsToUnknown() {
            Job job = createRunningJob(3);

            job.markFailed(null);

            assertThat(job.getErrorMessage()).isEqualTo("Unknown error");
        }
    }
}
