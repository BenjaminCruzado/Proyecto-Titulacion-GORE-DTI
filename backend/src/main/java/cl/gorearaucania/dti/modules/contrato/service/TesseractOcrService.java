package cl.gorearaucania.dti.modules.contrato.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Invokes the locally installed Tesseract executable without a shell or remote service. */
@Component
public class TesseractOcrService {
    private final String executable;
    private final String language;
    private final int dpi;
    private final long pageTimeoutMillis;

    public TesseractOcrService(
            @Value("${google.drive.processing.ocr.executable:tesseract}") String executable,
            @Value("${google.drive.processing.ocr.language:spa}") String language,
            @Value("${google.drive.processing.ocr.dpi:250}") int dpi,
            @Value("${google.drive.processing.ocr.page-timeout-millis:12000}") long pageTimeoutMillis) {
        this.executable = executable;
        this.language = normalizeLanguage(language);
        this.dpi = Math.max(100, Math.min(dpi, 400));
        this.pageTimeoutMillis = Math.max(500, Math.min(pageTimeoutMillis, 60_000));
    }

    public String recognize(Path image, long deadlineNanos) throws IOException {
        Path output = Files.createTempFile("gore-ocr-result-", ".txt");
        Process process = null;
        try {
            long remainingNanos = deadlineNanos - System.nanoTime();
            long timeoutMillis = Math.min(pageTimeoutMillis, Math.max(0, TimeUnit.NANOSECONDS.toMillis(remainingNanos)));
            if (timeoutMillis <= 0) throw new GoogleDriveDocumentTextExtractor.ProcessingTimeoutException();
            List<String> command = List.of(executable, image.toAbsolutePath().toString(), "stdout", "-l", language,
                    "--psm", "3", "--dpi", Integer.toString(dpi));
            process = new ProcessBuilder(command).redirectOutput(output.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if (!process.waitFor(timeoutMillis, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                process.waitFor(2, TimeUnit.SECONDS);
                if (System.nanoTime() >= deadlineNanos) throw new GoogleDriveDocumentTextExtractor.ProcessingTimeoutException();
                throw new PageTimeoutException();
            }
            if (System.nanoTime() >= deadlineNanos) throw new GoogleDriveDocumentTextExtractor.ProcessingTimeoutException();
            if (process.exitValue() != 0) throw new IOException("Tesseract no pudo reconocer esta imagen.");
            return Files.readString(output, StandardCharsets.UTF_8);
        } catch (InterruptedException e) {
            if (process != null) process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("El reconocimiento OCR fue interrumpido.", e);
        } finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
            Files.deleteIfExists(output);
        }
    }

    private static String normalizeLanguage(String language) {
        String candidate = language == null ? "spa" : language.trim();
        if (!candidate.matches("[a-zA-Z]{3}(\\+[a-zA-Z]{3})?")) return "spa";
        return candidate.toLowerCase(java.util.Locale.ROOT);
    }

    static final class PageTimeoutException extends IOException { }
}
