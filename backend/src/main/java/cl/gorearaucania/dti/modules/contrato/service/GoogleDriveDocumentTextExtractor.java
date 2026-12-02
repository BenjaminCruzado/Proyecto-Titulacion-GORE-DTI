package cl.gorearaucania.dti.modules.contrato.service;

import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.apache.poi.EncryptedDocumentException;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Extracts supported content locally. Document paths are temporary and never derived from Drive names. */
@Component
public class GoogleDriveDocumentTextExtractor {
    private static final String PDF = "application/pdf";
    private static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    private static final String DOCS = "application/vnd.google-apps.document";
    private final TesseractOcrService ocr;
    @Value("${google.drive.processing.ocr.dpi:250}") private int configuredDpi = 250;
    @Value("${google.drive.processing.ocr.max-pages:200}") private int configuredMaxPages = 200;
    @Value("${google.drive.processing.ocr.max-image-pixels:25000000}") private long configuredMaxImagePixels = 25_000_000;
    @Value("${google.drive.processing.ocr.min-page-text-chars:20}") private int configuredMinPageTextChars = 20;

    @Autowired
    public GoogleDriveDocumentTextExtractor(TesseractOcrService ocr) { this.ocr = ocr; }

    /** Kept for focused unit tests and the legacy directly constructed processor. */
    public GoogleDriveDocumentTextExtractor() { this(new TesseractOcrService("tesseract", "spa", 250, 12_000)); }

    public boolean supports(String name, String mimeType) {
        if (PDF.equalsIgnoreCase(mimeType) || DOCX.equalsIgnoreCase(mimeType)
                || "text/plain".equalsIgnoreCase(mimeType) || "text/markdown".equalsIgnoreCase(mimeType)
                || "image/png".equalsIgnoreCase(mimeType) || "image/jpeg".equalsIgnoreCase(mimeType)) return true;
        if (DOCS.equalsIgnoreCase(mimeType) || "application/vnd.google-apps.spreadsheet".equalsIgnoreCase(mimeType)
                || "application/vnd.google-apps.presentation".equalsIgnoreCase(mimeType)
                || "application/vnd.google-apps.drawing".equalsIgnoreCase(mimeType)) return true;
        String ext = extension(name);
        return ("txt".equals(ext) || "md".equals(ext)) && "application/octet-stream".equalsIgnoreCase(mimeType);
    }

    public Extraction extract(Path file, String name, String sourceMime, String contentMime, int minimumPdfTextChars,
                              int maxExtractedChars) throws IOException {
        return extract(file, name, sourceMime, contentMime, minimumPdfTextChars, maxExtractedChars, Long.MAX_VALUE);
    }

    public Extraction extract(Path file, String name, String sourceMime, String contentMime, int minimumPdfTextChars,
                              int maxExtractedChars, long deadlineNanos) throws IOException {
        return extract(file, name, sourceMime, contentMime, minimumPdfTextChars, maxExtractedChars, deadlineNanos, () -> {});
    }

    public Extraction extract(Path file, String name, String sourceMime, String contentMime, int minimumPdfTextChars,
                              int maxExtractedChars, long deadlineNanos, Runnable onOcr) throws IOException {
        checkDeadline(deadlineNanos);
        byte[] prefix = new byte[8];
        int count;
        try (var input = Files.newInputStream(file)) { count = input.read(prefix); }
        if (count <= 0 || Files.size(file) == 0) return Extraction.failure("VACIO", "El archivo está vacío.");

        if (isPdf(contentMime, sourceMime)) {
            if (!startsWith(prefix, count, "%PDF-".getBytes(StandardCharsets.US_ASCII)))
                return Extraction.failure("MIME_INVALIDO", "El contenido no coincide con un PDF válido.");
            return extractPdf(file, minimumPdfTextChars, maxExtractedChars, deadlineNanos, onOcr);
        }
        if (isImage(contentMime, sourceMime)) return extractImage(file, contentMime, sourceMime, maxExtractedChars, deadlineNanos, onOcr);
        if (isDocx(contentMime, sourceMime)) {
            if (startsWith(prefix, count, new byte[] {(byte) 0xd0, (byte) 0xcf, 0x11, (byte) 0xe0,
                    (byte) 0xa1, (byte) 0xb1, 0x1a, (byte) 0xe1}))
                return Extraction.failure("PROTEGIDO", "El archivo Office está cifrado o no usa el formato DOCX.");
            if (count < 4 || prefix[0] != 'P' || prefix[1] != 'K')
                return Extraction.failure("MIME_INVALIDO", "El contenido no parece un DOCX válido.");
            return extractDocx(file, maxExtractedChars, deadlineNanos);
        }
        if (isPlainText(contentMime, sourceMime, name)) {
            String text = decodeText(file, maxExtractedChars);
            if (text.isBlank()) return Extraction.failure("VACIO", "El archivo no contiene texto.");
            boolean truncated = Files.size(file) > maxExtractedChars + 4 || text.length() > maxExtractedChars;
            return Extraction.text("EXTRAIDO", text.substring(0, Math.min(text.length(), maxExtractedChars)), List.of(), truncated);
        }
        return Extraction.failure("NO_COMPATIBLE", "El formato no está habilitado para extracción en esta etapa.");
    }

    private Extraction extractPdf(Path file, int minimumChars, int maxChars, long deadlineNanos, Runnable onOcr) throws IOException {
        return extractPdfBatch(file, minimumChars, maxChars, deadlineNanos, 1, onOcr);
    }

    /** Processes only the pages that fit in the current batch. The caller persists the cursor and page results. */
    Extraction extractPdfBatch(Path file, int minimumChars, int maxChars, long deadlineNanos,
            int firstPage, Runnable onOcr) throws IOException {
        try (PDDocument document = Loader.loadPDF(file.toFile())) {
            if (document.isEncrypted() && !document.getCurrentAccessPermission().canExtractContent())
                return Extraction.failure("PROTEGIDO", "El PDF está protegido contra extracción de contenido.");
            int pageCount = document.getNumberOfPages();
            if (pageCount > maxPages()) return new Extraction("EXCEDE_PAGINAS", null, pageCount, List.of(), false,
                    "El PDF supera el máximo de páginas configurado.");
            if (firstPage > pageCount) return new Extraction("EXTRAIDO", "", pageCount, List.of(), false, null,
                    true, pageCount + 1, null);
            List<GoogleDriveDtos.ReferenciaPagina> references = new ArrayList<>();
            StringBuilder all = new StringBuilder();
            boolean usedOcr = false;
            boolean ocrFailure = false;
            boolean truncated = false;
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            PDFRenderer renderer = new PDFRenderer(document);
            for (int page = firstPage; page <= pageCount; page++) {
                if (Thread.currentThread().isInterrupted() || System.nanoTime() >= deadlineNanos)
                    return batchExtraction(pageCount, references, all, usedOcr, ocrFailure, truncated, false, page,
                            Thread.currentThread().isInterrupted() ? "CANCELACION" : "LIMITE_LOTE");
                long pageStarted = System.nanoTime();
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                String pageText;
                try { pageText = stripper.getText(document).strip(); }
                catch (IOException | RuntimeException e) {
                    if (Thread.currentThread().isInterrupted() || System.nanoTime() >= deadlineNanos)
                        return batchExtraction(pageCount, references, all, usedOcr, ocrFailure, truncated, false, page,
                                Thread.currentThread().isInterrupted() ? "CANCELACION_EXTRACCION_TEXTO" : "LIMITE_LOTE_EXTRACCION_TEXTO");
                    references.add(new GoogleDriveDtos.ReferenciaPagina(page, null, "DIGITAL", "ERROR_EXTRACCION",
                            "No se pudo extraer el texto digital de esta página.", "EXTRACCION_TEXTO", elapsedMillis(pageStarted)));
                    ocrFailure = true;
                    continue;
                }
                if (isSufficientPageText(pageText, pageThreshold(minimumChars))) {
                    truncated |= appendPage(all, references, page, pageText, "DIGITAL", "EXTRAIDO", null, maxChars,
                            null, elapsedMillis(pageStarted));
                    continue;
                }
                usedOcr = true;
                PDRectangle box = document.getPage(page - 1).getCropBox();
                int dpi = dpi();
                long width = Math.round(box.getWidth() * dpi / 72.0);
                long height = Math.round(box.getHeight() * dpi / 72.0);
                if (width <= 0 || height <= 0 || width > maxImageSide() || height > maxImageSide()
                        || width * height > maxPixels()) {
                    ocrFailure = true;
                    references.add(new GoogleDriveDtos.ReferenciaPagina(page, null, "OCR", "EXCEDE_DIMENSIONES",
                            "La página excede las dimensiones máximas para OCR.", "RENDER_PAGINA", elapsedMillis(pageStarted)));
                    continue;
                }
                Path pageImage = Files.createTempFile("gore-drive-page-", ".png");
                String pagePhase = "RENDER_PAGINA";
                try {
                    var image = renderer.renderImageWithDPI(page - 1, dpi, ImageType.RGB);
                    if (!ImageIO.write(image, "png", pageImage.toFile())) throw new IOException("No se pudo preparar la página para OCR.");
                    image.flush();
                    if (Thread.currentThread().isInterrupted() || System.nanoTime() >= deadlineNanos)
                        return batchExtraction(pageCount, references, all, usedOcr, ocrFailure, truncated, false, page,
                                Thread.currentThread().isInterrupted() ? "CANCELACION_RENDER_PAGINA" : "LIMITE_LOTE_RENDER_PAGINA");
                    onOcr.run();
                    pagePhase = "OCR";
                    String recognized = ocr.recognize(pageImage, deadlineNanos).strip();
                    if (recognized.isBlank()) {
                        ocrFailure = true;
                        references.add(new GoogleDriveDtos.ReferenciaPagina(page, null, "OCR", "OCR_SIN_TEXTO",
                                "Tesseract no reconoció texto en esta página.", "OCR", elapsedMillis(pageStarted)));
                    } else truncated |= appendPage(all, references, page, recognized, "OCR", "OCR_EXTRAIDO", null, maxChars,
                            null, elapsedMillis(pageStarted));
                } catch (ProcessingTimeoutException e) {
                    return batchExtraction(pageCount, references, all, usedOcr, ocrFailure, truncated, false, page,
                            "LIMITE_LOTE_" + pagePhase);
                } catch (IOException e) {
                    if (Thread.currentThread().isInterrupted())
                        return batchExtraction(pageCount, references, all, usedOcr, ocrFailure, truncated, false, page,
                                "CANCELACION_" + pagePhase);
                    if (System.nanoTime() >= deadlineNanos)
                        return batchExtraction(pageCount, references, all, usedOcr, ocrFailure, truncated, false, page,
                                "LIMITE_LOTE_" + pagePhase);
                    ocrFailure = true;
                    boolean pageTimeout = e instanceof TesseractOcrService.PageTimeoutException;
                    boolean renderFailure = "RENDER_PAGINA".equals(pagePhase);
                    references.add(new GoogleDriveDtos.ReferenciaPagina(page, null, "OCR",
                            pageTimeout ? "TIEMPO_AGOTADO" : renderFailure ? "ERROR_RENDER" : "ERROR_OCR",
                            pageTimeout ? "El OCR superó el tiempo máximo de esta página."
                                    : renderFailure ? "No se pudo renderizar esta página del PDF." : "No se pudo reconocer el texto de esta página.",
                            pagePhase, elapsedMillis(pageStarted)));
                } finally {
                    try { Files.deleteIfExists(pageImage); } catch (IOException ignored) { }
                }
            }
            if (pageCount == 0) return new Extraction("REQUIERE_OCR", null, 0, references, false, null,
                    true, 1, null);
            return batchExtraction(pageCount, references, all, usedOcr, ocrFailure, truncated, true, pageCount + 1, null);
        } catch (org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException e) {
            return Extraction.failure("PROTEGIDO", "El PDF requiere contraseña.");
        } catch (ProcessingTimeoutException e) {
            return new Extraction("PROCESANDO", null, null, List.of(), false,
                    "El lote terminó antes de iniciar la siguiente página.", false, firstPage, "LIMITE_LOTE");
        } catch (TesseractOcrService.PageTimeoutException e) {
            return Extraction.failure("TIEMPO_AGOTADO", "El OCR superó el tiempo máximo de esta imagen.");
        } catch (IOException e) {
            throw e;
        } catch (RuntimeException e) {
            return Extraction.failure("DAÑADO", "No se pudo leer el contenido PDF.");
        }
    }

    private static Extraction batchExtraction(int pageCount, List<GoogleDriveDtos.ReferenciaPagina> pages,
            StringBuilder text, boolean usedOcr, boolean pageFailure, boolean truncated, boolean complete,
            int nextPage, String phase) {
        boolean anyText = pages.stream().anyMatch(page -> page.texto() != null && !page.texto().isBlank());
        boolean hasFailure = pageFailure || pages.stream().anyMatch(page -> page.estado() != null
                && !List.of("EXTRAIDO", "OCR_EXTRAIDO").contains(page.estado()));
        String status = !complete ? "PROCESANDO" : !anyText && hasFailure ? "ERROR_OCR"
                : usedOcr ? (hasFailure ? "OCR_PARCIAL" : "OCR_EXTRAIDO") : hasFailure ? "OCR_PARCIAL" : "EXTRAIDO";
        return new Extraction(status, text.toString().strip(), pageCount, List.copyOf(pages), truncated,
                hasFailure ? "Una o más páginas requieren revisión." : complete ? null : "El PDF continuará en el siguiente lote.",
                complete, nextPage, phase);
    }

    private static long elapsedMillis(long startNanos) { return java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos); }

    private Extraction extractImage(Path file, String contentMime, String sourceMime, int maxChars, long deadlineNanos, Runnable onOcr) {
        String expected = "image/png".equalsIgnoreCase(contentMime) || "image/png".equalsIgnoreCase(sourceMime) ? "png" : "jpeg";
        try (ImageInputStream input = ImageIO.createImageInputStream(file.toFile())) {
            if (input == null) return Extraction.failure("MIME_INVALIDO", "No se pudo validar la imagen.");
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) return Extraction.failure("MIME_INVALIDO", "El contenido no es una imagen PNG o JPG válida.");
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                String actual = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!(expected.equals(actual) || ("jpeg".equals(expected) && "jpg".equals(actual))))
                    return Extraction.failure("MIME_INVALIDO", "El contenido de la imagen no coincide con su tipo MIME.");
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || width > maxImageSide() || height > maxImageSide()
                        || (long) width * height > maxPixels())
                    return Extraction.failure("EXCEDE_DIMENSIONES", "La imagen supera las dimensiones máximas para OCR.");
            } finally { reader.dispose(); }
        } catch (IOException | RuntimeException e) {
            return Extraction.failure("DAÑADO", "No se pudo validar la imagen.");
        }
        try {
            checkDeadline(deadlineNanos);
            // Tesseract accepts PNG/JPEG directly. Its input path remains the random temporary Drive download.
            onOcr.run();
            String text = ocr.recognize(file, deadlineNanos).strip();
            if (text.isBlank()) return Extraction.failure("OCR_SIN_TEXTO", "Tesseract no reconoció texto en la imagen.");
            boolean truncated = text.length() > maxChars;
            text = text.substring(0, Math.min(text.length(), maxChars));
            return new Extraction("OCR_EXTRAIDO", text, null,
                    List.of(new GoogleDriveDtos.ReferenciaPagina(1, text, "OCR", "OCR_EXTRAIDO", null)), truncated, null);
        } catch (ProcessingTimeoutException e) {
            throw e;
        } catch (TesseractOcrService.PageTimeoutException e) {
            return Extraction.failure("TIEMPO_AGOTADO", "El OCR superó el tiempo máximo de esta imagen.");
        } catch (IOException e) {
            return Extraction.failure("ERROR_OCR", "No se pudo reconocer el texto de la imagen.");
        }
    }

    private static Extraction extractDocx(Path file, int maxChars, long deadlineNanos) {
        try (var input = Files.newInputStream(file); XWPFDocument document = new XWPFDocument(input);
             XWPFWordExtractor extractor = new XWPFWordExtractor(document)) {
            String text = extractor.getText();
            checkDeadline(deadlineNanos);
            if (text == null || text.isBlank()) return Extraction.failure("VACIO", "El documento no contiene texto extraíble.");
            boolean truncated = text.length() > maxChars;
            return Extraction.text("EXTRAIDO", text.substring(0, Math.min(text.length(), maxChars)), List.of(), truncated);
        } catch (EncryptedDocumentException e) {
            return Extraction.failure("PROTEGIDO", "El DOCX está protegido con contraseña.");
        } catch (ProcessingTimeoutException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            return Extraction.failure("DAÑADO", "No se pudo leer el contenido DOCX.");
        }
    }

    private static String decodeText(Path file, int maxChars) throws IOException {
        byte[] bytes;
        try (var input = Files.newInputStream(file)) { bytes = input.readNBytes(maxChars + 4); }
        int offset = 0;
        java.nio.charset.Charset charset = StandardCharsets.UTF_8;
        if (bytes.length >= 3 && (bytes[0] & 0xff) == 0xef && (bytes[1] & 0xff) == 0xbb && (bytes[2] & 0xff) == 0xbf) offset = 3;
        else if (bytes.length >= 2 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xfe) { charset = StandardCharsets.UTF_16LE; offset = 2; }
        else if (bytes.length >= 2 && (bytes[0] & 0xff) == 0xfe && (bytes[1] & 0xff) == 0xff) { charset = StandardCharsets.UTF_16BE; offset = 2; }
        String text;
        try {
            text = charset.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes, offset, bytes.length - offset)).toString();
        } catch (CharacterCodingException e) {
            text = new String(bytes, offset, bytes.length - offset, java.nio.charset.Charset.forName("windows-1252"));
        }
        if (text.indexOf('\0') >= 0) throw new IOException("El archivo no parece texto plano.");
        long controls = text.chars().filter(c -> c < 0x20 && c != '\n' && c != '\r' && c != '\t' && c != '\f').count();
        if (!text.isEmpty() && controls * 100 > text.length()) throw new IOException("El archivo contiene datos binarios.");
        return text.length() > maxChars ? text.substring(0, maxChars) : text;
    }

    private static boolean isSufficientPageText(String text, int documentMinimum) {
        int threshold = Math.max(1, Math.min(documentMinimum, 100));
        long useful = text.codePoints().filter(Character::isLetterOrDigit).count();
        return useful >= threshold;
    }

    private static boolean appendPage(StringBuilder all, List<GoogleDriveDtos.ReferenciaPagina> pages, int page,
            String content, String origin, String status, String error, int maxChars, String phase, Long durationMillis) {
        int remaining = Math.max(0, maxChars - all.length());
        String bounded = content.substring(0, Math.min(remaining, content.length()));
        boolean truncated = content.length() > remaining;
        pages.add(new GoogleDriveDtos.ReferenciaPagina(page, bounded, origin, status, error, phase, durationMillis));
        if (!bounded.isBlank()) all.append(bounded).append('\n');
        return truncated;
    }

    private int dpi() { return Math.max(100, Math.min(configuredDpi, 400)); }
    private int pageThreshold(int fallback) {
        return configuredMinPageTextChars > 0 ? Math.max(1, Math.min(configuredMinPageTextChars, 100)) : Math.max(1, fallback);
    }
    private int maxPages() { return Math.max(1, Math.min(configuredMaxPages, 1000)); }
    private int maxImageSide() { return 20_000; }
    private long maxPixels() { return Math.max(1, Math.min(configuredMaxImagePixels, 100_000_000)); }
    private static String extension(String name) { return name != null && name.lastIndexOf('.') >= 0 ? name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : ""; }
    private static boolean isPdf(String contentMime, String sourceMime) { return PDF.equalsIgnoreCase(contentMime) || PDF.equalsIgnoreCase(sourceMime); }
    private static boolean isImage(String contentMime, String sourceMime) {
        return "image/png".equalsIgnoreCase(contentMime) || "image/jpeg".equalsIgnoreCase(contentMime)
                || "image/png".equalsIgnoreCase(sourceMime) || "image/jpeg".equalsIgnoreCase(sourceMime);
    }
    private static boolean isDocx(String contentMime, String sourceMime) {
        return DOCX.equalsIgnoreCase(contentMime) || DOCX.equalsIgnoreCase(sourceMime)
                || (DOCS.equalsIgnoreCase(sourceMime) && DOCX.equalsIgnoreCase(contentMime));
    }
    private static boolean isPlainText(String contentMime, String sourceMime, String name) {
        String ext = extension(name);
        boolean supportedMime = "text/plain".equalsIgnoreCase(sourceMime) || "text/markdown".equalsIgnoreCase(sourceMime)
                || "text/plain".equalsIgnoreCase(contentMime) || "text/markdown".equalsIgnoreCase(contentMime)
                || "application/octet-stream".equalsIgnoreCase(sourceMime);
        return supportedMime && ("txt".equals(ext) || "md".equals(ext) || "text/plain".equalsIgnoreCase(sourceMime)
                || "text/markdown".equalsIgnoreCase(sourceMime) || "text/plain".equalsIgnoreCase(contentMime)
                || "text/markdown".equalsIgnoreCase(contentMime));
    }
    private static boolean startsWith(byte[] actual, int count, byte[] expected) {
        if (count < expected.length) return false;
        for (int i = 0; i < expected.length; i++) if (actual[i] != expected[i]) return false;
        return true;
    }
    private static void checkDeadline(long deadlineNanos) {
        if (System.nanoTime() >= deadlineNanos) throw new ProcessingTimeoutException();
    }

    static final class ProcessingTimeoutException extends RuntimeException { }
    public record Extraction(String status, String text, Integer pageCount,
                             List<GoogleDriveDtos.ReferenciaPagina> pages, boolean truncated, String error,
                             boolean complete, int nextPage, String phaseError) {
        Extraction(String status, String text, Integer pageCount, List<GoogleDriveDtos.ReferenciaPagina> pages,
                boolean truncated, String error) {
            this(status, text, pageCount, pages, truncated, error, true, pageCount == null ? 1 : pageCount + 1, null);
        }
        static Extraction failure(String status, String error) { return new Extraction(status, null, null, List.of(), false, error); }
        static Extraction text(String status, String text, List<GoogleDriveDtos.ReferenciaPagina> pages, boolean truncated) {
            return new Extraction(status, text, null, pages, truncated, null);
        }
    }
}
