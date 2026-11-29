package dociq_backend.infrastructure.worker;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for DocumentProcessingService's countWords helper.
 *
 * WHY we test this separately:
 *   countWords feeds into the analysis pipeline — if it returns wrong counts,
 *   the word count stored in analysis results is wrong for every document.
 *
 * HOW we access it:
 *   countWords is package-private (not private), so this test class in the
 *   same package can call it directly. No reflection, no Spring context.
 *   We pass null for the constructor dependencies because countWords()
 *   doesn't use any of them — it's a pure function.
 *
 * WHY @NullAndEmptySource:
 *   JUnit 5 provides this to automatically test with null AND "" inputs.
 *   Saves writing two separate test methods for the same edge case.
 *
 * WHY @ValueSource:
 *   Like @CsvSource but simpler — when the test parameter is a single value.
 *   Each string in the array runs as its own test case.
 */
@DisplayName("DocumentProcessingService — countWords")
class DocumentProcessingServiceTest {

    // We only need the countWords method, which uses no injected dependencies.
    // Passing nulls for constructor args is safe because countWords never touches them.
    private final DocumentProcessingService service =
            new DocumentProcessingService(null, null, null);

    @ParameterizedTest(name = "returns 0 for: \"{0}\"")
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t\n"})
    @DisplayName("returns 0 for null, empty, or whitespace-only input")
    void returnsZeroForBlankInput(String input) {
        assertThat(service.countWords(input)).isZero();
    }

    @Test
    @DisplayName("counts words in a normal sentence")
    void countsNormalSentence() {
        assertThat(service.countWords("Hello world from Dociq")).isEqualTo(4);
    }

    @Test
    @DisplayName("handles multiple spaces between words")
    void handlesMultipleSpaces() {
        assertThat(service.countWords("hello   world   test")).isEqualTo(3);
    }

    @Test
    @DisplayName("handles leading and trailing whitespace")
    void handlesLeadingTrailingWhitespace() {
        assertThat(service.countWords("  hello world  ")).isEqualTo(2);
    }

    @Test
    @DisplayName("single word returns 1")
    void singleWord() {
        assertThat(service.countWords("hello")).isEqualTo(1);
    }
}
