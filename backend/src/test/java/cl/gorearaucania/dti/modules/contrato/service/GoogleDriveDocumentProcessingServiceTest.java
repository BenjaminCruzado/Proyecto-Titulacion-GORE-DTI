package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.Miga;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class GoogleDriveDocumentProcessingServiceTest {
    @TempDir Path temp;

    @Test void traversesEveryPageAndSubfolderAndContinuesAfterPerDocumentError() throws Exception {
        FakeDrive drive = new FakeDrive();
        drive.pages.put("root|null", new DriveProcessingGateway.DrivePage(List.of(
                folder("child"), file("good", "nota.md", "text/markdown", "20", true),
                file("broken", "broken.txt", "text/plain", "4", true)), "page-2", false));
        drive.pages.put("root|page-2", new DriveProcessingGateway.DrivePage(List.of(
                file("denied", "denied.txt", "text/plain", "8", false), file("large", "large.md", "text/markdown", "1000", true)), null, false));
        drive.pages.put("child|null", new DriveProcessingGateway.DrivePage(List.of(
                file("nested", "nested.txt", "text/plain", "12", true)), null, false));
        Path good = temp.resolve("good.md"); Files.writeString(good, "texto correcto en markdown");
        Path nested = temp.resolve("nested.txt"); Files.writeString(nested, "contenido de la subcarpeta");
        drive.downloads.put("good", new DriveProcessingGateway.DownloadedFile(good, "text/markdown", Files.size(good)));
        drive.downloads.put("nested", new DriveProcessingGateway.DownloadedFile(nested, "text/plain", Files.size(nested)));

        var result = new GoogleDriveDocumentProcessingService(new GoogleDriveDocumentTextExtractor())
                .process(drive, 27, "root", 10, 100, 1000, 40, Duration.ofSeconds(5), 2);

        assertEquals("LICITACION", result.carpetaNombre());
        assertTrue(drive.pagesRequested.contains("root|page-2"));
        assertTrue(drive.pagesRequested.contains("child|null"));
        assertEquals(List.of("good", "broken", "denied", "large", "nested"),
                result.documentos().stream().map(r -> r.id()).toList());
        assertEquals("EXTRAIDO", result.documentos().get(0).estado());
        assertEquals("ERROR", result.documentos().get(1).estado());
        assertEquals("SIN_PERMISO", result.documentos().get(2).estado());
        assertEquals("EXCEDE_TAMANO", result.documentos().get(3).estado());
        assertEquals("EXTRAIDO", result.documentos().get(4).estado());
        assertFalse(Files.exists(good));
        assertFalse(Files.exists(nested));
    }

    @Test void stopsAtDocumentLimitAndDoesNotDownloadUnauthorizedFolder() {
        FakeDrive drive = new FakeDrive();
        drive.pages.put("root|null", new DriveProcessingGateway.DrivePage(List.of(
                file("a", "a.txt", "text/plain", "1", false), file("b", "b.txt", "text/plain", "1", false)), null, false));
        var result = new GoogleDriveDocumentProcessingService(new GoogleDriveDocumentTextExtractor())
                .process(drive, 27, "root", 1, 100, 100, 0, Duration.ofSeconds(3), 1000);
        assertEquals(1, result.documentos().size());
        assertTrue(result.limiteDocumentosAlcanzado());
        assertEquals("SIN_PERMISO", result.documentos().getFirst().estado());
        assertTrue(drive.downloadsCalled.isEmpty());
    }

    @Test void rejectsFolderOutsideRootBeforeListingOrDownloading() {
        FakeDrive drive = new FakeDrive(); drive.authorized = false;
        assertThrows(ResponseStatusException.class, () -> new GoogleDriveDocumentProcessingService(new GoogleDriveDocumentTextExtractor())
                .process(drive, 27, "foreign", 10, 100, 100, 0, Duration.ofSeconds(3), 1000));
        assertTrue(drive.pagesRequested.isEmpty());
        assertTrue(drive.downloadsCalled.isEmpty());
    }

    @Test void appliesTheProcessingDeadlineBeforeStartingAnotherDrivePage() {
        FakeDrive drive = new FakeDrive();
        var result = new GoogleDriveDocumentProcessingService(new GoogleDriveDocumentTextExtractor())
                .process(drive, 27, "root", 10, 100, 100, 0, Duration.ofNanos(1), 1000);
        assertTrue(result.limiteTiempoAlcanzado());
        assertTrue(drive.pagesRequested.isEmpty());
    }

    @Test void progressiveBatchesKeepPageCursorAndDoNotRepeatCompletedDocuments() {
        FakeDrive drive = new FakeDrive();
        drive.pages.put("root|null", new DriveProcessingGateway.DrivePage(List.of(
                file("a", "a.txt", "text/plain", "1", false), file("b", "b.txt", "text/plain", "1", false)), "page-2", false));
        drive.pages.put("root|page-2", new DriveProcessingGateway.DrivePage(List.of(
                file("c", "c.txt", "text/plain", "1", false)), null, false));
        var service = new GoogleDriveDocumentProcessingService(new GoogleDriveDocumentTextExtractor());
        var session = service.newSession("root");
        List<String> finished = new ArrayList<>();
        var listener = new GoogleDriveDocumentProcessingService.ProgressListener() {
            @Override public boolean isCompleted(String id) { return finished.contains(id); }
            @Override public void result(cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ResultadoDocumento result) {
                finished.add(result.id());
            }
        };

        var first = service.processBatch(drive, 27, session, 10, 100, 100, 0, Duration.ofSeconds(3), 2, 1, listener);
        var second = service.processBatch(drive, 27, session, 10, 100, 100, 0, Duration.ofSeconds(3), 2, 1, listener);
        var third = service.processBatch(drive, 27, session, 10, 100, 100, 0, Duration.ofSeconds(3), 2, 1, listener);
        var last = service.processBatch(drive, 27, session, 10, 100, 100, 0, Duration.ofSeconds(3), 2, 1, listener);

        assertTrue(first.hasMore());
        assertTrue(second.hasMore());
        assertTrue(third.hasMore());
        assertTrue(last.done());
        assertEquals(List.of("a", "b", "c"), finished);
        assertEquals(List.of("root|null", "root|page-2"), drive.pagesRequested);
    }

    @Test void scannedPdfContinuesAcrossBatchesPreservingEarlierPagesAndDeletingEachDownload() throws Exception {
        Path source = temp.resolve("scanned-mixed.pdf");
        try (org.apache.pdfbox.pdmodel.PDDocument document = new org.apache.pdfbox.pdmodel.PDDocument()) {
            var digital = new org.apache.pdfbox.pdmodel.PDPage();
            document.addPage(digital);
            try (var stream = new org.apache.pdfbox.pdmodel.PDPageContentStream(document, digital)) {
                stream.beginText(); stream.setFont(new org.apache.pdfbox.pdmodel.font.PDType1Font(
                        org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName.HELVETICA), 12);
                stream.newLineAtOffset(50, 700); stream.showText("Texto digital de la primera página"); stream.endText();
            }
            document.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            document.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            document.save(source.toFile());
        }
        TesseractOcrService ocr = mock(TesseractOcrService.class);
        java.util.concurrent.atomic.AtomicInteger ocrCalls = new java.util.concurrent.atomic.AtomicInteger();
        when(ocr.recognize(any(), anyLong())).thenAnswer(invocation -> {
            int call = ocrCalls.incrementAndGet();
            if (call == 2) throw new GoogleDriveDocumentTextExtractor.ProcessingTimeoutException();
            return call == 1 ? "Texto OCR de página dos" : "Texto OCR de página tres";
        });
        var processor = new GoogleDriveDocumentProcessingService(new GoogleDriveDocumentTextExtractor(ocr));
        FakeDrive drive = new FakeDrive();
        drive.pages.put("root|null", new DriveProcessingGateway.DrivePage(List.of(file("pdf", "scan.pdf", "application/pdf",
                Long.toString(Files.size(source)), true)), null, false));
        drive.downloadSources.put("pdf", source);
        var session = processor.newSession("root");
        java.util.Map<String, cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ResultadoDocumento> results = new java.util.HashMap<>();
        var listener = new GoogleDriveDocumentProcessingService.ProgressListener() {
            @Override public boolean isCompleted(String id) { return results.containsKey(id) && !"PROCESANDO".equals(results.get(id).estado()); }
            @Override public cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ResultadoDocumento currentResult(String id) { return results.get(id); }
            @Override public void result(cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ResultadoDocumento result) { results.put(result.id(), result); }
        };

        var first = processor.processBatch(drive, 27, session, 100, 25_000_000, 500_000, 40,
                Duration.ofSeconds(10), 1000, 10, listener);
        var intermediate = results.get("pdf");
        assertEquals("PROCESANDO", intermediate.estado());
        assertEquals(3, intermediate.paginaSiguiente());
        assertEquals(List.of(1, 2), intermediate.paginas().stream().map(page -> page.pagina()).toList());
        assertTrue(first.hasMore());

        var second = processor.processBatch(drive, 27, session, 100, 25_000_000, 500_000, 40,
                Duration.ofSeconds(10), 1000, 10, listener);
        var finished = results.get("pdf");
        assertTrue(second.done());
        assertEquals("OCR_EXTRAIDO", finished.estado());
        assertEquals(List.of(1, 2, 3), finished.paginas().stream().map(page -> page.pagina()).toList());
        assertTrue(finished.texto().contains("Texto digital"));
        assertTrue(finished.texto().contains("Texto OCR de página dos"));
        assertTrue(finished.texto().contains("Texto OCR de página tres"));
        assertEquals(2, drive.downloadsCalled.size());
        assertEquals(3, ocrCalls.get());
        assertTrue(Files.exists(source));
        assertEquals(0, drive.temporaryDownloads.stream().filter(Files::exists).count());
    }

    @Test void cancellationDuringPdfOcrKeepsCompletedPagesForResume() throws Exception {
        Path source = temp.resolve("cancel-resume.pdf");
        try (org.apache.pdfbox.pdmodel.PDDocument document = new org.apache.pdfbox.pdmodel.PDDocument()) {
            document.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            document.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            document.save(source.toFile());
        }
        TesseractOcrService ocr = mock(TesseractOcrService.class);
        java.util.concurrent.CountDownLatch pageStarted = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger ocrCalls = new java.util.concurrent.atomic.AtomicInteger();
        when(ocr.recognize(any(), anyLong())).thenAnswer(invocation -> {
            if (ocrCalls.incrementAndGet() == 1) {
                pageStarted.countDown();
                try { new java.util.concurrent.CountDownLatch(1).await(); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                return "Texto de página uno";
            }
            return "Texto de página dos";
        });
        var processor = new GoogleDriveDocumentProcessingService(new GoogleDriveDocumentTextExtractor(ocr));
        FakeDrive drive = new FakeDrive();
        drive.pages.put("root|null", new DriveProcessingGateway.DrivePage(List.of(file("pdf-cancel", "cancel.pdf", "application/pdf",
                Long.toString(Files.size(source)), true)), null, false));
        drive.downloadSources.put("pdf-cancel", source);
        var session = processor.newSession("root");
        java.util.Map<String, cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ResultadoDocumento> results = new java.util.HashMap<>();
        var listener = new GoogleDriveDocumentProcessingService.ProgressListener() {
            @Override public boolean isCompleted(String id) { return results.containsKey(id) && !"PROCESANDO".equals(results.get(id).estado()); }
            @Override public cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ResultadoDocumento currentResult(String id) { return results.get(id); }
            @Override public void result(cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ResultadoDocumento result) { results.put(result.id(), result); }
            @Override public boolean cancelled() { return Thread.currentThread().isInterrupted(); }
        };
        java.util.concurrent.atomic.AtomicReference<GoogleDriveDocumentProcessingService.BatchResult> stopped = new java.util.concurrent.atomic.AtomicReference<>();
        Thread worker = new Thread(() -> stopped.set(processor.processBatch(drive, 27, session, 100, 25_000_000,
                500_000, 40, Duration.ofSeconds(10), 1000, 10, listener)));
        worker.start();
        assertTrue(pageStarted.await(3, java.util.concurrent.TimeUnit.SECONDS));
        worker.interrupt();
        worker.join(3000);

        var partial = results.get("pdf-cancel");
        assertFalse(worker.isAlive());
        assertNotNull(stopped.get());
        assertEquals("PROCESANDO", partial.estado());
        assertEquals(2, partial.paginaSiguiente());
        assertEquals(List.of(1), partial.paginas().stream().map(page -> page.pagina()).toList());

        var resumed = processor.processBatch(drive, 27, session, 100, 25_000_000, 500_000, 40,
                Duration.ofSeconds(10), 1000, 10, listener);
        assertTrue(resumed.done());
        assertEquals(List.of(1, 2), results.get("pdf-cancel").paginas().stream().map(page -> page.pagina()).toList());
        assertTrue(results.get("pdf-cancel").texto().contains("Texto de página uno"));
        assertEquals(2, ocrCalls.get());
        assertEquals(2, drive.downloadsCalled.size());
        assertEquals(0, drive.temporaryDownloads.stream().filter(Files::exists).count());
    }

    private static DriveProcessingGateway.DriveEntry file(String id, String name, String mime, String size, boolean canDownload) {
        return new DriveProcessingGateway.DriveEntry(id, name, mime, size, canDownload);
    }
    private static DriveProcessingGateway.DriveEntry folder(String id) {
        return new DriveProcessingGateway.DriveEntry(id, id, "application/vnd.google-apps.folder", null, true);
    }

    private static class FakeDrive implements DriveProcessingGateway {
        final Map<String, DrivePage> pages = new HashMap<>();
        final Map<String, DownloadedFile> downloads = new HashMap<>();
        final Map<String, Path> downloadSources = new HashMap<>();
        final List<Path> temporaryDownloads = new ArrayList<>();
        final List<String> pagesRequested = new ArrayList<>();
        final List<String> downloadsCalled = new ArrayList<>();
        boolean authorized = true;
        @Override public Miga validateFolder(Integer employeeId, String folderId, long deadlineNanos) {
            if (!authorized) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "outside root");
            return new Miga(folderId, "LICITACION");
        }
        @Override public DrivePage listChildren(Integer employeeId, String folderId, String pageToken, int pageSize, long deadlineNanos) {
            String key = folderId + "|" + pageToken;
            pagesRequested.add(key);
            return pages.getOrDefault(key, new DrivePage(List.of(), null, false));
        }
        @Override public DownloadedFile download(Integer employeeId, String parentFolderId, DriveEntry entry,
                long maxBytes, long deadlineNanos) throws ProcessingLimitException {
            downloadsCalled.add(entry.id());
            if ("broken".equals(entry.id())) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "download failed");
            Path source = downloadSources.get(entry.id());
            if (source != null) {
                try {
                    Path copy = Files.createTempFile("drive-test-", ".pdf");
                    Files.copy(source, copy, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    temporaryDownloads.add(copy);
                    return new DownloadedFile(copy, "application/pdf", Files.size(copy));
                } catch (java.io.IOException e) { throw new IllegalStateException(e); }
            }
            return downloads.get(entry.id());
        }
    }
}
