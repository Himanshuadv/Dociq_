package dociq_backend.infrastructure.storage;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for the MimeTypeUtils utility class.
 *
 * WHY @ParameterizedTest:
 *   resolveExtension() is a pure function: input → output, no side effects.
 *   Instead of writing 3 nearly identical test methods, we use @CsvSource
 *   to run the SAME assertion with different input/output pairs.
 *   This is DRY without sacrificing clarity — each row in CsvSource
 *   is a separate test case in the JUnit report.
 *
 * WHY we test a utility class:
 *   MimeTypeUtils is called by DocumentService AND LocalFileStorageService.
 *   A wrong extension means files get saved as .bin instead of .pdf.
 *   The user can't download their document. Worth 15 minutes of testing.
 */
@DisplayName("MimeTypeUtils")
class MimeTypeUtilsTest {

    @ParameterizedTest(name = "resolveExtension(\"{0}\") → \"{1}\"")
    @CsvSource({
            "application/pdf,                                                              .pdf",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document,       .docx",
            "text/plain,                                                                    .bin",
            "image/png,                                                                     .bin",
            "'',                                                                            .bin"
    })
    @DisplayName("resolves MIME type to file extension")
    void resolveExtension(String mimeType, String expectedExtension) {
        assertThat(MimeTypeUtils.resolveExtension(mimeType))
                .isEqualTo(expectedExtension);
    }

    @Test
    @DisplayName("ALLOWED_MIME_TYPES contains PDF and DOCX")
    void allowedTypesContainExpectedMimes() {
        assertThat(MimeTypeUtils.ALLOWED_MIME_TYPES)
                .containsExactlyInAnyOrder(
                        "application/pdf",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                );
    }

    @Test
    @DisplayName("ALLOWED_MIME_TYPES rejects unknown types")
    void allowedTypesRejectUnknown() {
        assertThat(MimeTypeUtils.ALLOWED_MIME_TYPES)
                .doesNotContain("text/plain", "image/png", "application/zip");
    }
}
