package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.Estado;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.EstadoTrabajo;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ReferenciaPagina;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ResultadoDocumento;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class GoogleDriveProcessingJobServiceTest {
    @Test void storesProgressInMemoryPaginatesResultsAndRestrictsOwner() throws Exception {
        GoogleDriveService drive = mock(GoogleDriveService.class);
        GoogleDriveDocumentProcessingService processor = mock(GoogleDriveDocumentProcessingService.class);
        when(drive.status(7)).thenReturn(new Estado(true, "dti@gorearaucania.cl", "CONECTADO"));
        doAnswer(invocation -> {
            var listener = invocation.getArgument(10, GoogleDriveDocumentProcessingService.ProgressListener.class);
            var entry = new DriveProcessingGateway.DriveEntry("file-1", "bases.pdf", "application/pdf", "100", true);
            listener.discovered(entry);
            listener.result(new ResultadoDocumento("file-1", "bases.pdf", "application/pdf", "100", "OCR_EXTRAIDO",
                    "texto", 1, List.of(new ReferenciaPagina(1, "texto", "OCR", "OCR_EXTRAIDO", null)), false, null));
            return new GoogleDriveDocumentProcessingService.BatchResult("LICITACION", true, false, false, false, 1);
        }).when(processor).processBatch(any(), eq(7), any(), anyInt(), anyLong(), anyLong(), anyInt(), any(Duration.class),
                anyInt(), anyInt(), any());
        var jobs = new GoogleDriveProcessingJobService(drive, processor, 100, 25_000_000, 500_000, 40, 45,
                1000, 10, 5, 10, 10, 1, 4);

        var started = jobs.start(7, "authorized-folder");
        EstadoTrabajo status;
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        do {
            status = jobs.status(7, started.jobId());
            if ("COMPLETADO".equals(status.estado())) break;
            Thread.sleep(10);
        } while (System.nanoTime() < until);

        assertEquals("COMPLETADO", status.estado());
        var page = jobs.documents(7, started.jobId(), 0, 20);
        assertEquals(1, page.total());
        assertEquals("OCR_EXTRAIDO", page.documentos().getFirst().estado());
        assertEquals("OCR", page.documentos().getFirst().paginas().getFirst().origen());
        assertTrue(page.documentos().getFirst().textoTruncado());
        var denied = assertThrows(ResponseStatusException.class, () -> jobs.status(8, started.jobId()));
        assertEquals(HttpStatus.NOT_FOUND, denied.getStatusCode());
    }

    @Test void requiresAnIndividualDriveConnectionBeforeCreatingAJob() {
        GoogleDriveService drive = mock(GoogleDriveService.class);
        when(drive.status(7)).thenReturn(new Estado(false, null, "NO_CONECTADO"));
        var jobs = new GoogleDriveProcessingJobService(drive, mock(GoogleDriveDocumentProcessingService.class),
                100, 25_000_000, 500_000, 40, 45, 1000, 10, 2_000_000, 10_000_000, 10, 1, 4);
        var error = assertThrows(ResponseStatusException.class, () -> jobs.start(7, "folder"));
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
    }

    @Test void automaticallyContinuesTheSameJobAndKeepsPartialPdfPagesBetweenBatches() throws Exception {
        GoogleDriveService drive = mock(GoogleDriveService.class);
        GoogleDriveDocumentProcessingService processor = mock(GoogleDriveDocumentProcessingService.class);
        when(drive.status(7)).thenReturn(new Estado(true, "dti@gorearaucania.cl", "CONECTADO"));
        java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
        doAnswer(invocation -> {
            int batch = calls.incrementAndGet();
            var listener = invocation.getArgument(10, GoogleDriveDocumentProcessingService.ProgressListener.class);
            var entry = new DriveProcessingGateway.DriveEntry("pdf-1", "bases.pdf", "application/pdf", "1000", true);
            listener.discovered(entry);
            if (batch == 1) {
                listener.result(new ResultadoDocumento("pdf-1", "bases.pdf", "application/pdf", "1000", "PROCESANDO",
                        "Texto página uno", 2, List.of(new ReferenciaPagina(1, "Texto página uno", "OCR", "OCR_EXTRAIDO", null)),
                        false, "Continúa página 2", 2, "LIMITE_LOTE", "sha256"));
                return new GoogleDriveDocumentProcessingService.BatchResult("LICITACION", false, true, false, false, 1, true);
            }
            ResultadoDocumento previous = listener.currentResult("pdf-1");
            assertEquals(2, previous.paginaSiguiente());
            assertEquals(1, previous.paginas().size());
            listener.result(new ResultadoDocumento("pdf-1", "bases.pdf", "application/pdf", "1000", "OCR_EXTRAIDO",
                    "Texto página uno\nTexto página dos", 2,
                    List.of(previous.paginas().getFirst(), new ReferenciaPagina(2, "Texto página dos", "OCR", "OCR_EXTRAIDO", null)),
                    false, null, null, null, "sha256"));
            return new GoogleDriveDocumentProcessingService.BatchResult("LICITACION", true, false, false, false, 1);
        }).when(processor).processBatch(any(), eq(7), any(), anyInt(), anyLong(), anyLong(), anyInt(), any(Duration.class),
                anyInt(), anyInt(), any());
        var jobs = new GoogleDriveProcessingJobService(drive, processor, 100, 25_000_000, 500_000, 40, 45,
                1000, 10, 2_000_000, 10_000_000, 10, 1, 4);

        var started = jobs.start(7, "authorized-folder");
        EstadoTrabajo status;
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        do {
            status = jobs.status(7, started.jobId());
            if ("COMPLETADO".equals(status.estado())) break;
            Thread.sleep(10);
        } while (System.nanoTime() < until);

        assertEquals("COMPLETADO", status.estado());
        assertEquals(2, calls.get());
        var document = jobs.documents(7, started.jobId(), 0, 20).documentos().getFirst();
        assertEquals(List.of(1, 2), document.paginas().stream().map(ReferenciaPagina::pagina).toList());
        assertTrue(document.texto().contains("Texto página uno"));
        assertTrue(document.texto().contains("Texto página dos"));
        assertEquals("sha256", document.huellaContenido());
    }

    @Test void expiresTerminalJobsAndReleasesTheirRetainedText() throws Exception {
        GoogleDriveService drive = mock(GoogleDriveService.class);
        GoogleDriveDocumentProcessingService processor = mock(GoogleDriveDocumentProcessingService.class);
        when(drive.status(7)).thenReturn(new Estado(true, "dti@gorearaucania.cl", "CONECTADO"));
        java.util.concurrent.atomic.AtomicInteger batch = new java.util.concurrent.atomic.AtomicInteger();
        doAnswer(invocation -> {
            int current = batch.incrementAndGet();
            var listener = invocation.getArgument(10, GoogleDriveDocumentProcessingService.ProgressListener.class);
            var entry = new DriveProcessingGateway.DriveEntry("file-" + current, "doc.txt", "text/plain", "10", true);
            listener.discovered(entry);
            listener.result(new ResultadoDocumento(entry.id(), entry.name(), entry.mimeType(), "10", "EXTRAIDO",
                    "1234567890", null, List.of(), false, null));
            return new GoogleDriveDocumentProcessingService.BatchResult("LICITACION", true, false, false, false, 1);
        }).when(processor).processBatch(any(), eq(7), any(), anyInt(), anyLong(), anyLong(), anyInt(), any(Duration.class),
                anyInt(), anyInt(), any());
        var jobs = new GoogleDriveProcessingJobService(drive, processor, 100, 25_000_000, 500_000, 40, 45,
                1000, 10, 2_000_000, 10, 10, 1, 4);

        var expired = jobs.start(7, "folder-1");
        awaitCompleted(jobs, 7, expired.jobId());
        var jobsField = GoogleDriveProcessingJobService.class.getDeclaredField("jobs");
        jobsField.setAccessible(true);
        @SuppressWarnings("unchecked") var retained = (java.util.Map<String, Object>) jobsField.get(jobs);
        Object oldJob = retained.get(expired.jobId());
        var updatedAt = oldJob.getClass().getDeclaredField("updatedAt");
        updatedAt.setAccessible(true);
        updatedAt.set(oldJob, java.time.Instant.now().minus(Duration.ofHours(3)));

        var next = jobs.start(7, "folder-2");
        awaitCompleted(jobs, 7, next.jobId());
        var unavailable = assertThrows(ResponseStatusException.class, () -> jobs.status(7, expired.jobId()));
        assertEquals(HttpStatus.NOT_FOUND, unavailable.getStatusCode());
        var result = jobs.documents(7, next.jobId(), 0, 10).documentos().getFirst();
        assertEquals("1234567890", result.texto());
        assertFalse(result.textoTruncado());
    }

    private static EstadoTrabajo awaitCompleted(GoogleDriveProcessingJobService jobs, int owner, String id) throws Exception {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        EstadoTrabajo status;
        do {
            status = jobs.status(owner, id);
            if ("COMPLETADO".equals(status.estado())) return status;
            Thread.sleep(10);
        } while (System.nanoTime() < until);
        return status;
    }
}
