package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import java.util.List;
import javax.imageio.ImageIO;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GoogleDriveDocumentTextExtractorTest {
    private static final String PDF = "application/pdf";
    private static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    private final TesseractOcrService ocr = mock(TesseractOcrService.class);
    private final GoogleDriveDocumentTextExtractor extractor = new GoogleDriveDocumentTextExtractor(ocr);

    @TempDir Path temp;

    @Test void extractsPdfWithPageReferences() throws Exception {
        Path file = temp.resolve("bases.pdf");
        try (PDDocument document = new PDDocument()) {
            addPdfPage(document, "BASES DE LICITACION pagina uno");
            addPdfPage(document, "REQUISITOS DE LA PAGINA DOS");
            document.save(file.toFile());
        }
        var result = extractor.extract(file, "bases.pdf", PDF, PDF, 10, 10_000);
        assertEquals("EXTRAIDO", result.status());
        assertEquals(2, result.pageCount());
        assertEquals(2, result.pages().size());
        assertEquals(1, result.pages().get(0).pagina());
        assertTrue(result.text().contains("BASES DE LICITACION"));
    }

    @Test void recognizesImageOnlyPdfByOcr() throws Exception {
        Path file = temp.resolve("scan.pdf");
        try (PDDocument document = new PDDocument()) { document.addPage(new PDPage()); document.save(file.toFile()); }
        when(ocr.recognize(any(), anyLong())).thenReturn("Texto OCR de prueba");
        var result = extractor.extract(file, "scan.pdf", PDF, PDF, 40, 10_000);
        assertEquals("OCR_EXTRAIDO", result.status());
        assertEquals(1, result.pageCount());
        assertEquals("Texto OCR de prueba", result.text());
        assertEquals("OCR", result.pages().get(0).origen());
    }

    @Test void mixedPdfRunsOcrOnlyOnPagesWithoutSufficientDigitalText() throws Exception {
        Path file = temp.resolve("mixed.pdf");
        try (PDDocument document = new PDDocument()) {
            addPdfPage(document, "Texto digital suficiente en esta página");
            document.addPage(new PDPage());
            document.save(file.toFile());
        }
        when(ocr.recognize(any(), anyLong())).thenReturn("Texto OCR en página dos");
        var result = extractor.extract(file, "mixed.pdf", PDF, PDF, 40, 10_000);
        assertEquals("OCR_EXTRAIDO", result.status());
        assertEquals(2, result.pages().size());
        assertEquals("DIGITAL", result.pages().get(0).origen());
        assertEquals("OCR", result.pages().get(1).origen());
        assertTrue(result.text().indexOf("Texto digital") < result.text().indexOf("Texto OCR"));
        verify(ocr, times(1)).recognize(any(), anyLong());
    }

    @Test void incrementalPdfContinuesAtNextPendingPageWithoutRepeatingFinishedPages() throws Exception {
        Path file = temp.resolve("incremental.pdf");
        try (PDDocument document = new PDDocument()) {
            addPdfPage(document, "Texto digital suficiente en página uno");
            document.addPage(new PDPage());
            document.addPage(new PDPage());
            document.save(file.toFile());
        }
        java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
        when(ocr.recognize(any(), anyLong())).thenAnswer(invocation -> {
            int call = calls.incrementAndGet();
            if (call == 2) throw new GoogleDriveDocumentTextExtractor.ProcessingTimeoutException();
            return "Texto OCR página " + (call == 1 ? 2 : 3);
        });

        var first = extractor.extractPdfBatch(file, 20, 10_000, Long.MAX_VALUE, 1, () -> {});
        assertFalse(first.complete());
        assertEquals(3, first.pageCount());
        assertEquals(3, first.nextPage());
        assertEquals(List.of(1, 2), first.pages().stream().map(page -> page.pagina()).toList());
        assertEquals("DIGITAL", first.pages().getFirst().origen());
        assertEquals("Texto OCR página 2", first.pages().get(1).texto());

        var second = extractor.extractPdfBatch(file, 20, 10_000, Long.MAX_VALUE, first.nextPage(), () -> {});
        assertTrue(second.complete());
        assertEquals(List.of(3), second.pages().stream().map(page -> page.pagina()).toList());
        assertEquals("Texto OCR página 3", second.text());
        verify(ocr, times(3)).recognize(any(), anyLong());
    }

    @Test void pageOcrTimeoutIsRecordedAndLaterPagesStillRun() throws Exception {
        Path file = temp.resolve("page-timeout.pdf");
        try (PDDocument document = new PDDocument()) { document.addPage(new PDPage()); document.addPage(new PDPage()); document.save(file.toFile()); }
        when(ocr.recognize(any(), anyLong())).thenThrow(new TesseractOcrService.PageTimeoutException())
                .thenReturn("Texto reconocido en la segunda página");

        var result = extractor.extractPdfBatch(file, 40, 10_000, Long.MAX_VALUE, 1, () -> {});
        assertTrue(result.complete());
        assertEquals("OCR_PARCIAL", result.status());
        assertEquals("TIEMPO_AGOTADO", result.pages().getFirst().estado());
        assertEquals("OCR", result.pages().getFirst().faseError());
        assertNotNull(result.pages().getFirst().duracionMillis());
        assertEquals(2, result.pages().get(1).pagina());
        assertTrue(result.text().contains("segunda página"));
    }

    @Test void keepsPartialResultWhenOcrPageFails() throws Exception {
        Path file = temp.resolve("partial.pdf");
        try (PDDocument document = new PDDocument()) { document.addPage(new PDPage()); document.save(file.toFile()); }
        when(ocr.recognize(any(), anyLong())).thenThrow(new IOException("offline"));
        var result = extractor.extract(file, "partial.pdf", PDF, PDF, 40, 10_000);
        assertEquals("ERROR_OCR", result.status());
        assertEquals("ERROR_OCR", result.pages().get(0).estado());
        assertNotNull(result.error());
    }

    @Test void validatesAndRecognizesPngAndRejectsMimeMismatch() throws Exception {
        Path png = temp.resolve("scan.png");
        ImageIO.write(new BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB), "png", png.toFile());
        when(ocr.recognize(any(), anyLong())).thenReturn("Imagen reconocida");
        assertTrue(extractor.supports("scan.png", "image/png"));
        var result = extractor.extract(png, "scan.png", "image/png", "image/png", 40, 1000);
        assertEquals("OCR_EXTRAIDO", result.status());
        assertEquals("OCR", result.pages().get(0).origen());
        assertEquals("MIME_INVALIDO", extractor.extract(png, "scan.jpg", "image/jpeg", "image/jpeg", 40, 1000).status());
    }

    @Test void recognizesJpegAndRejectsImagesOverPixelLimit() throws Exception {
        Path jpg = temp.resolve("scan.jpg");
        ImageIO.write(new BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB), "jpg", jpg.toFile());
        when(ocr.recognize(any(), anyLong())).thenReturn("Texto de fotografía");
        assertTrue(extractor.supports("scan.jpg", "image/jpeg"));
        assertEquals("OCR_EXTRAIDO", extractor.extract(jpg, "scan.jpg", "image/jpeg", "image/jpeg", 40, 1000).status());

        var maxPixels = GoogleDriveDocumentTextExtractor.class.getDeclaredField("configuredMaxImagePixels");
        maxPixels.setAccessible(true); maxPixels.setLong(extractor, 100);
        assertEquals("EXCEDE_DIMENSIONES", extractor.extract(jpg, "scan.jpg", "image/jpeg", "image/jpeg", 40, 1000).status());
    }

    @Test void rejectsPdfOverPageLimitBeforeRendering() throws Exception {
        Path file = temp.resolve("many-pages.pdf");
        try (PDDocument document = new PDDocument()) { document.addPage(new PDPage()); document.addPage(new PDPage()); document.save(file.toFile()); }
        var maxPages = GoogleDriveDocumentTextExtractor.class.getDeclaredField("configuredMaxPages");
        maxPages.setAccessible(true); maxPages.setInt(extractor, 1);
        var result = extractor.extract(file, "many-pages.pdf", PDF, PDF, 40, 1000);
        assertEquals("EXCEDE_PAGINAS", result.status());
        assertEquals(2, result.pageCount());
    }

    @Test void rejectsDamagedAndPasswordProtectedPdf() throws Exception {
        Path damaged = temp.resolve("damaged.pdf");
        Files.writeString(damaged, "not a pdf");
        assertEquals("MIME_INVALIDO", extractor.extract(damaged, "damaged.pdf", PDF, PDF, 40, 1000).status());

        Path protectedPdf = temp.resolve("protected.pdf");
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage());
            StandardProtectionPolicy policy = new StandardProtectionPolicy("owner", "user", new AccessPermission());
            policy.setEncryptionKeyLength(128);
            document.protect(policy);
            document.save(protectedPdf.toFile());
        }
        assertEquals("PROTEGIDO", extractor.extract(protectedPdf, "protected.pdf", PDF, PDF, 40, 1000).status());
    }

    @Test void extractsDocxAndHandlesEmptyOrDamagedDocx() throws Exception {
        Path valid = temp.resolve("bases.docx");
        try (XWPFDocument doc = new XWPFDocument()) {
            doc.createParagraph().createRun().setText("Contenido verificable del contrato");
            try (var output = Files.newOutputStream(valid)) { doc.write(output); }
        }
        var result = extractor.extract(valid, "bases.docx", DOCX, DOCX, 40, 1000);
        assertEquals("EXTRAIDO", result.status());
        assertTrue(result.text().contains("Contenido verificable"));

        Path empty = temp.resolve("empty.docx");
        try (XWPFDocument doc = new XWPFDocument(); var output = Files.newOutputStream(empty)) { doc.write(output); }
        assertEquals("VACIO", extractor.extract(empty, "empty.docx", DOCX, DOCX, 40, 1000).status());

        Path damaged = temp.resolve("damaged.docx");
        Files.write(damaged, new byte[] {'P', 'K', 3, 4, 1, 2, 3});
        assertEquals("DAÑADO", extractor.extract(damaged, "damaged.docx", DOCX, DOCX, 40, 1000).status());

        Path encrypted = temp.resolve("encrypted.docx");
        Files.write(encrypted, new byte[] {(byte) 0xd0, (byte) 0xcf, 0x11, (byte) 0xe0,
                (byte) 0xa1, (byte) 0xb1, 0x1a, (byte) 0xe1});
        assertEquals("PROTEGIDO", extractor.extract(encrypted, "encrypted.docx", DOCX, DOCX, 40, 1000).status());
    }

    @Test void readsMarkdownWithUtf8AndLegacyFallbackAndRespectsOutputLimit() throws Exception {
        Path utf8 = temp.resolve("nota.md");
        Files.writeString(utf8, "Adjudicación y contrato", java.nio.charset.StandardCharsets.UTF_8);
        var result = extractor.extract(utf8, "nota.md", "text/markdown", "text/markdown", 40, 8);
        assertEquals("EXTRAIDO", result.status());
        assertEquals(8, result.text().length());
        assertTrue(result.truncated());

        Path legacy = temp.resolve("nota.txt");
        Files.write(legacy, "licitación pública".getBytes(Charset.forName("windows-1252")));
        assertTrue(extractor.extract(legacy, "nota.txt", "text/plain", "text/plain", 40, 100).text().contains("licitación"));
    }

    @Test void detectsEmptyAndMimeContentMismatch() throws Exception {
        Path empty = temp.resolve("empty.txt"); Files.createFile(empty);
        assertEquals("VACIO", extractor.extract(empty, "empty.txt", "text/plain", "text/plain", 40, 100).status());
        Path mismatch = temp.resolve("fake.pdf"); Files.writeString(mismatch, "texto que no es pdf");
        assertEquals("MIME_INVALIDO", extractor.extract(mismatch, "fake.pdf", PDF, PDF, 40, 100).status());
    }

    private static void addPdfPage(PDDocument document, String text) throws Exception {
        PDPage page = new PDPage(); document.addPage(page);
        try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
            stream.beginText();
            stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
            stream.newLineAtOffset(50, 700);
            stream.showText(text);
            stream.endText();
        }
    }
}
