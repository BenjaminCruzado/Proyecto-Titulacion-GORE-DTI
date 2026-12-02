package cl.gorearaucania.dti.modules.contrato.service;

import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.Miga;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ResultadoDocumento;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ResultadoProcesamiento;
import java.nio.file.Files;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import cl.gorearaucania.dti.modules.contrato.service.DriveProcessingGateway.DriveEntry;
import cl.gorearaucania.dti.modules.contrato.service.DriveProcessingGateway.DrivePage;
import org.springframework.stereotype.Service;

/** Walks one selected, already-authorized Drive subtree and processes one document at a time. */
@Service
public class GoogleDriveDocumentProcessingService {
    private final GoogleDriveDocumentTextExtractor extractor;

    public GoogleDriveDocumentProcessingService(GoogleDriveDocumentTextExtractor extractor) {
        this.extractor = extractor;
    }

    ProcessingSession newSession(String folderId) { return new ProcessingSession(folderId); }

    BatchResult processBatch(DriveProcessingGateway drive, Integer employeeId, ProcessingSession session,
            int maxDocuments, long maxBytesPerFile, long maxExtractedChars, int minPdfTextChars,
            Duration maxDuration, int pageSize, int maxBatchDocuments, ProgressListener listener) {
        long deadline = System.nanoTime() + maxDuration.toNanos();
        if (session.selected == null) session.selected = drive.validateFolder(employeeId, session.folderId, deadline);
        int processed = 0;
        boolean timeLimit = false;
        while (true) {
            if (listener.cancelled()) return new BatchResult(session.selected.nombre(), false, true, false,
                    session.incompleteSearch, session.documentsSeen);
            if (System.nanoTime() >= deadline) { timeLimit = true; break; }
            boolean continuingDocument = session.inFlightEntry != null;
            FolderCursor folder;
            DriveEntry entry;
            if (continuingDocument) {
                folder = session.inFlightFolder;
                entry = session.inFlightEntry;
            } else {
                if (session.current == null) {
                    if (session.pendingFolders.isEmpty()) return new BatchResult(session.selected.nombre(), true, false,
                            false, session.incompleteSearch, session.documentsSeen);
                    session.current = session.pendingFolders.removeLast();
                }
                folder = session.current;
                if (folder.entries == null || folder.index >= folder.entries.size()) {
                    if (folder.entries != null && (folder.nextPageToken == null || folder.nextPageToken.isBlank())) {
                        session.current = null;
                        continue;
                    }
                    String requestToken = folder.entries == null ? null : folder.nextPageToken;
                    try {
                        DrivePage page = drive.listChildren(employeeId, folder.id, requestToken, pageSize, deadline);
                        folder.entries = page.entries();
                        folder.index = 0;
                        folder.nextPageToken = page.nextPageToken();
                        session.incompleteSearch |= page.incompleteSearch();
                    } catch (RuntimeException e) {
                        if (System.nanoTime() >= deadline) { timeLimit = true; break; }
                        listener.folderError(folder.id, "No se pudo consultar el contenido de una carpeta autorizada.");
                        session.current = null;
                        continue;
                    }
                }
                if (folder.index >= folder.entries.size()) continue;
                entry = folder.entries.get(folder.index++);
                if ("application/vnd.google-apps.folder".equals(entry.mimeType())) {
                    if (session.visitedFolders.add(entry.id())) session.pendingFolders.add(new FolderCursor(entry.id()));
                    continue;
                }
                if ("application/vnd.google-apps.shortcut".equals(entry.mimeType())) continue;
                if (session.documentsSeen >= maxDocuments)
                    return new BatchResult(session.selected.nombre(), false, true, true, session.incompleteSearch, session.documentsSeen);
                session.documentsSeen++;
                session.inFlightFolder = folder;
                session.inFlightId = entry.id();
                session.inFlightEntry = entry;
            }
            if(!continuingDocument)listener.discovered(entry);
            if (!continuingDocument && listener.isCompleted(entry)) { session.clearInFlight(); continue; }
            ResultadoDocumento previous = listener.currentResult(entry.id());
            ResultadoDocumento result = processOne(drive, employeeId, folder.id, entry, previous, maxBytesPerFile,
                    maxExtractedChars, minPdfTextChars, deadline, state -> listener.status(entry, state));
            listener.result(result);
            processed++;
            if (listener.cancelled()) return new BatchResult(session.selected.nombre(), false, true, false,
                    session.incompleteSearch, session.documentsSeen);
            if ("PROCESANDO".equals(result.estado())) {
                timeLimit = true;
                break;
            }
            session.clearInFlight();
            if (System.nanoTime() >= deadline) { timeLimit = true; break; }
            if (processed >= maxBatchDocuments)
                return new BatchResult(session.selected.nombre(), false, true, false, session.incompleteSearch, session.documentsSeen);
        }
        return new BatchResult(session.selected.nombre(), false, true, false, session.incompleteSearch, session.documentsSeen, timeLimit);
    }

    public ResultadoProcesamiento process(DriveProcessingGateway drive, Integer employeeId, String folderId,
            int maxDocuments, long maxBytesPerFile, long maxExtractedChars, int minPdfTextChars,
            Duration maxDuration, int pageSize) {
        return process(drive, employeeId, folderId, maxDocuments, maxBytesPerFile, maxExtractedChars,
                minPdfTextChars, maxDuration, pageSize, ProgressListener.NONE, true);
    }

    ResultadoProcesamiento process(DriveProcessingGateway drive, Integer employeeId, String folderId,
            int maxDocuments, long maxBytesPerFile, long maxExtractedChars, int minPdfTextChars,
            Duration maxDuration, int pageSize, ProgressListener listener, boolean collectResults) {
        long deadline = System.nanoTime() + maxDuration.toNanos();
        Miga selected;
        try { selected = drive.validateFolder(employeeId, folderId, deadline); }
        catch (RuntimeException e) {
            if (expired(deadline)) return new ResultadoProcesamiento(folderId, folderId, List.of(), false, true, false);
            throw e;
        }
        List<ResultadoDocumento> results = new ArrayList<>();
        ArrayDeque<String> pendingFolders = new ArrayDeque<>();
        Set<String> visitedFolders = new HashSet<>();
        pendingFolders.add(folderId);
        visitedFolders.add(folderId);
        boolean documentLimit = false;
        boolean timeLimit = false;
        boolean incomplete = false;
        int documentCount = 0;

        walk: while (!pendingFolders.isEmpty()) {
            String currentFolder = pendingFolders.removeLast();
            String pageToken = null;
            do {
                if (expired(deadline)) { timeLimit = true; break walk; }
                DriveProcessingGateway.DrivePage page;
                try {
                    page = drive.listChildren(employeeId, currentFolder, pageToken, pageSize, deadline);
                } catch (RuntimeException e) {
                    if (expired(deadline)) { timeLimit = true; break walk; }
                    var folderError = error(currentFolder, "No se pudo consultar el contenido de una carpeta autorizada.", "ERROR_CARPETA");
                    if (collectResults) results.add(folderError);
                    break;
                }
                incomplete |= page.incompleteSearch();
                for (DriveProcessingGateway.DriveEntry entry : page.entries()) {
                    if ("application/vnd.google-apps.folder".equals(entry.mimeType())) {
                        if (visitedFolders.add(entry.id())) pendingFolders.add(entry.id());
                        continue;
                    }
                    if ("application/vnd.google-apps.shortcut".equals(entry.mimeType())) continue;
                    if (documentCount >= maxDocuments) { documentLimit = true; break walk; }
                    documentCount++;
                    listener.discovered(entry);
                    if (listener.isCompleted(entry)) continue;
                    if (expired(deadline)) { timeLimit = true; break walk; }
                    ResultadoDocumento documentResult = processOne(drive, employeeId, currentFolder, entry, null, maxBytesPerFile,
                            maxExtractedChars, minPdfTextChars, deadline, state -> listener.status(entry, state));
                    listener.result(documentResult);
                    if (collectResults) results.add(documentResult);
                    if (expired(deadline)) { timeLimit = true; break walk; }
                }
                pageToken = page.nextPageToken();
            } while (pageToken != null && !pageToken.isBlank());
        }
        return new ResultadoProcesamiento(folderId, selected.nombre(), List.copyOf(results), documentLimit, timeLimit, incomplete);
    }

    private ResultadoDocumento processOne(DriveProcessingGateway drive, Integer employeeId, String parentFolder,
            DriveProcessingGateway.DriveEntry entry, ResultadoDocumento previous, long maxBytes, long maxChars,
            int minPdfChars, long deadline,
            Consumer<String> status) {
        if (!extractor.supports(entry.name(), entry.mimeType()))
            return result(entry, "NO_COMPATIBLE", null, null, false,
                    "El formato no está habilitado para extracción en esta etapa.");
        if (!entry.canDownload()) return result(entry, "SIN_PERMISO", null, null, false,
                "Google Drive no permite descargar este archivo con la cuenta conectada.");
        try {
            if (entry.size() != null && Long.parseLong(entry.size()) > maxBytes)
                return result(entry, "EXCEDE_TAMANO", null, null, false,
                        "El tamaño del archivo supera el límite configurado.");
        } catch (NumberFormatException ignored) { /* Se valida el tamaño real durante la descarga. */ }

        long processingStarted = System.nanoTime();
        DriveProcessingGateway.DownloadedFile downloaded = null;
        String downloadedAt = null;
        String[] phase = {"DESCARGA"};
        try {
            status.accept("DESCARGANDO");
            downloaded = drive.download(employeeId, parentFolder, entry, maxBytes, deadline);
            downloadedAt = Instant.now().toString();
            status.accept("EXTRAYENDO");
            if ("application/pdf".equalsIgnoreCase(entry.mimeType()) || "application/pdf".equalsIgnoreCase(downloaded.contentMimeType())) {
                phase[0] = "EXTRACCION_PDF";
                phase[0] = "VALIDACION_DOCUMENTO";
                String fingerprint = sha256(downloaded.path());
                if (previous != null && previous.huellaContenido() != null
                        && !previous.huellaContenido().equals(fingerprint)) previous = null;
                phase[0] = "EXTRACCION_PDF";
                int firstPage = previous != null && "PROCESANDO".equals(previous.estado())
                        && previous.paginaSiguiente() != null ? previous.paginaSiguiente() : 1;
                var chunk = extractor.extractPdfBatch(downloaded.path(), minPdfChars,
                        Math.toIntExact(Math.min(maxChars, Integer.MAX_VALUE)), deadline, firstPage,
                        () -> { phase[0] = "OCR"; status.accept("OCR"); });
                List<cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ReferenciaPagina> pages = new ArrayList<>();
                StringBuilder text = new StringBuilder();
                boolean truncated = false;
                if (previous != null && "PROCESANDO".equals(previous.estado())) {
                    pages.addAll(previous.paginas());
                    if (previous.texto() != null) text.append(previous.texto());
                    truncated = previous.textoTruncado();
                }
                pages.addAll(chunk.pages());
                if (chunk.text() != null && !chunk.text().isBlank()) {
                    if (!text.isEmpty()) text.append('\n');
                    int remaining = Math.max(0, (int) Math.min(Integer.MAX_VALUE, maxChars - text.length()));
                    String nextText = chunk.text();
                    if (nextText.length() > remaining) { nextText = nextText.substring(0, remaining); truncated = true; }
                    text.append(nextText);
                }
                truncated |= chunk.truncated();
                String finalStatus = chunk.complete() ? finalPdfStatus(pages) : "PROCESANDO";
                String message = chunk.complete() ? finalPdfMessage(finalStatus, pages) : "PDF en curso; continuará desde la página " + chunk.nextPage() + " en el siguiente lote.";
                if (truncated) message += " El texto se limitó para respetar los límites de memoria.";
                Integer totalPages = chunk.pageCount() != null ? chunk.pageCount()
                        : previous == null ? null : previous.cantidadPaginas();
                return new ResultadoDocumento(entry.id(), entry.name(), entry.mimeType(), Long.toString(downloaded.actualSize()),
                        finalStatus, text.toString().strip(), totalPages, List.copyOf(pages), truncated, message,
                        chunk.complete() ? null : chunk.nextPage(), chunk.phaseError(), fingerprint,
                        cumulativeMillis(previous, processingStarted),null,null,null,downloadedAt,
                        chunk.complete()?Instant.now().toString():null);
            }
            phase[0] = "EXTRACCION_TEXTO";
            var extraction = extractor.extract(downloaded.path(), entry.name(), entry.mimeType(),
                    downloaded.contentMimeType(), minPdfChars, Math.toIntExact(Math.min(maxChars, Integer.MAX_VALUE)), deadline,
                    () -> status.accept("OCR"));
            return new ResultadoDocumento(entry.id(), entry.name(), entry.mimeType(), Long.toString(downloaded.actualSize()),
                    extraction.status(), extraction.text(), extraction.pageCount(), extraction.pages(), extraction.truncated(), extraction.error(),
                    null, null, null, cumulativeMillis(previous, processingStarted),null,null,null,downloadedAt,
                    List.of("EXTRAIDO","OCR_EXTRAIDO").contains(extraction.status())&&!extraction.truncated()?Instant.now().toString():null);
        } catch (DriveProcessingGateway.ProcessingLimitException e) {
            return withDownloadTimestamp(new ResultadoDocumento(entry.id(), entry.name(), entry.mimeType(), entry.size(), "PROCESANDO", null,
                    null, List.of(), false, "El lote terminó durante la descarga; se reintentará en el siguiente lote.",
                    previous != null && previous.paginaSiguiente() != null ? previous.paginaSiguiente() : 1,
                    "LIMITE_LOTE_DESCARGA", previous == null ? null : previous.huellaContenido(),
                    cumulativeMillis(previous, processingStarted)),downloadedAt);
        } catch (GoogleDriveDocumentTextExtractor.ProcessingTimeoutException e) {
            if ("application/pdf".equalsIgnoreCase(entry.mimeType())) return withDownloadTimestamp(new ResultadoDocumento(entry.id(), entry.name(),
                    entry.mimeType(), entry.size(), "PROCESANDO", previous == null ? null : previous.texto(),
                    previous == null ? null : previous.cantidadPaginas(), previous == null ? List.of() : previous.paginas(),
                    previous != null && previous.textoTruncado(), "El lote terminó durante " + phase[0] + "; continuará en el siguiente lote.",
                    previous != null && previous.paginaSiguiente() != null ? previous.paginaSiguiente() : 1,
                    "LIMITE_LOTE_" + phase[0], previous == null ? null : previous.huellaContenido(),
                    cumulativeMillis(previous, processingStarted)),downloadedAt);
            return withDownloadTimestamp(timed(result(entry, "TIEMPO_AGOTADO", null, null, false, "Se agotó el tiempo máximo de procesamiento.", "OCR"),
                    previous, processingStarted),downloadedAt);
        } catch (org.springframework.web.server.ResponseStatusException e) {
            if (e.getStatusCode().value() == 413)
                return withDownloadTimestamp(timed(result(entry, "EXCEDE_TAMANO", null, null, false, "El archivo supera el límite configurado.", "DESCARGA"),
                        previous, processingStarted),downloadedAt);
            if (e.getStatusCode().value() == 403)
                return withDownloadTimestamp(timed(result(entry, "SIN_PERMISO", null, null, false, "La cuenta conectada no puede obtener este archivo.", "DESCARGA"),
                        previous, processingStarted),downloadedAt);
            if (expired(deadline) && "application/pdf".equalsIgnoreCase(entry.mimeType()))
                return new ResultadoDocumento(entry.id(), entry.name(), entry.mimeType(), entry.size(), "PROCESANDO",
                        previous == null ? null : previous.texto(), previous == null ? null : previous.cantidadPaginas(),
                        previous == null ? List.of() : previous.paginas(), previous != null && previous.textoTruncado(),
                        "El lote terminó durante " + phase[0] + "; continuará en el siguiente lote.",
                        previous != null && previous.paginaSiguiente() != null ? previous.paginaSiguiente() : 1,
                        "LIMITE_LOTE_" + phase[0], previous == null ? null : previous.huellaContenido(),
                        cumulativeMillis(previous, processingStarted));
            return withDownloadTimestamp(timed(result(entry, "ERROR", null, null, false, "No se pudo obtener o procesar este documento.", phase[0]),
                    previous, processingStarted),downloadedAt);
        } catch (RuntimeException e) {
            if (Thread.currentThread().isInterrupted() && "application/pdf".equalsIgnoreCase(entry.mimeType()))
                return new ResultadoDocumento(entry.id(), entry.name(), entry.mimeType(), entry.size(), "PROCESANDO",
                        previous == null ? null : previous.texto(), previous == null ? null : previous.cantidadPaginas(),
                        previous == null ? List.of() : previous.paginas(), previous != null && previous.textoTruncado(),
                        "El procesamiento se canceló y continuará desde la página pendiente al reanudar.",
                        previous != null && previous.paginaSiguiente() != null ? previous.paginaSiguiente() : 1,
                        "CANCELACION", previous == null ? null : previous.huellaContenido(),
                        cumulativeMillis(previous, processingStarted));
            if (expired(deadline))
                return "application/pdf".equalsIgnoreCase(entry.mimeType())
                        ? new ResultadoDocumento(entry.id(), entry.name(), entry.mimeType(), entry.size(), "PROCESANDO",
                                previous == null ? null : previous.texto(), previous == null ? null : previous.cantidadPaginas(),
                                previous == null ? List.of() : previous.paginas(), previous != null && previous.textoTruncado(),
                                "El lote terminó durante " + phase[0] + "; continuará en el siguiente lote.",
                                previous != null && previous.paginaSiguiente() != null ? previous.paginaSiguiente() : 1,
                                "LIMITE_LOTE_" + phase[0], previous == null ? null : previous.huellaContenido(),
                                cumulativeMillis(previous, processingStarted))
                        : timed(result(entry, "TIEMPO_AGOTADO", null, null, false, "Se agotó el tiempo máximo de procesamiento.", phase[0]),
                                previous, processingStarted);
            return timed(result(entry, "ERROR", null, null, false, "No se pudo obtener o procesar este documento.", phase[0]),
                    previous, processingStarted);
        } catch (Exception e) {
            return withDownloadTimestamp(timed(result(entry, "DAÑADO", null, null, false, "El archivo está dañado o no se pudo extraer su contenido.", phase[0]),
                    previous, processingStarted),downloadedAt);
        } finally {
            if (downloaded != null) try { Files.deleteIfExists(downloaded.path()); } catch (Exception ignored) { }
        }
    }

    private static boolean expired(long deadline) { return System.nanoTime() >= deadline; }

    private static String finalPdfStatus(List<cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ReferenciaPagina> pages) {
        boolean hasText = pages.stream().anyMatch(page -> page.texto() != null && !page.texto().isBlank());
        boolean hasFailure = pages.stream().anyMatch(page -> page.estado() != null
                && !List.of("EXTRAIDO", "OCR_EXTRAIDO").contains(page.estado()));
        boolean hasOcr = pages.stream().anyMatch(page -> "OCR".equals(page.origen()));
        if (!hasText && hasFailure) return "ERROR_OCR";
        if (hasFailure) return "OCR_PARCIAL";
        return hasOcr ? "OCR_EXTRAIDO" : "EXTRAIDO";
    }

    private static String finalPdfMessage(String status,
            List<cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ReferenciaPagina> pages) {
        if ("ERROR_OCR".equals(status)) return "Ninguna página produjo texto; revisa los errores individuales.";
        if ("OCR_PARCIAL".equals(status)) return "Una o más páginas requieren revisión; consulta su estado y fase de error.";
        return null;
    }

    private static String sha256(java.nio.file.Path file) throws java.io.IOException {
        try {
            var digest = java.security.MessageDigest.getInstance("SHA-256");
            try (var input = Files.newInputStream(file)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) >= 0) digest.update(buffer, 0, read);
            }
            return java.util.HexFormat.of().formatHex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    private static long cumulativeMillis(ResultadoDocumento previous, long started) {
        long prior = previous == null || previous.duracionMillis() == null ? 0 : previous.duracionMillis();
        return prior + java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    }

    private static ResultadoDocumento timed(ResultadoDocumento result, ResultadoDocumento previous, long started) {
        return new ResultadoDocumento(result.id(), result.nombre(), result.tipoMime(), result.tamanoBytes(), result.estado(),
                result.texto(), result.cantidadPaginas(), result.paginas(), result.textoTruncado(), result.mensajeError(),
                result.paginaSiguiente(), result.faseError(), result.huellaContenido(), cumulativeMillis(previous, started));
    }

    private static ResultadoDocumento withDownloadTimestamp(ResultadoDocumento result,String downloadedAt){
        return new ResultadoDocumento(result.id(),result.nombre(),result.tipoMime(),result.tamanoBytes(),result.estado(),result.texto(),
                result.cantidadPaginas(),result.paginas(),result.textoTruncado(),result.mensajeError(),result.paginaSiguiente(),result.faseError(),
                result.huellaContenido(),result.duracionMillis(),result.fechaModificacionDrive(),result.revisionDrive(),result.md5Drive(),
                downloadedAt,result.fechaExtraccion());
    }

    private static ResultadoDocumento result(DriveEntry entry, String status, String text,
            List<cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ReferenciaPagina> pages,
            boolean truncated, String message, String phase) {
        return new ResultadoDocumento(entry.id(), entry.name(), entry.mimeType(), entry.size(), status, text, null,
                pages == null ? List.of() : pages, truncated, message, null, phase, null, null);
    }

    interface ProgressListener {
        ProgressListener NONE = new ProgressListener() {};
        default boolean isCompleted(String fileId) { return false; }
        default boolean isCompleted(DriveEntry entry) { return isCompleted(entry.id()); }
        default void discovered(DriveProcessingGateway.DriveEntry entry) {}
        default void status(DriveProcessingGateway.DriveEntry entry, String status) {}
        default void result(ResultadoDocumento result) {}
        default ResultadoDocumento currentResult(String fileId) { return null; }
        default boolean cancelled() { return false; }
        default void folderError(String folderId, String message) {}
    }

    static final class ProcessingSession {
        final String folderId;
        final Deque<FolderCursor> pendingFolders = new ArrayDeque<>();
        final Set<String> visitedFolders = new HashSet<>();
        FolderCursor current;
        Miga selected;
        int documentsSeen;
        boolean incompleteSearch;
        FolderCursor inFlightFolder;
        String inFlightId;
        DriveEntry inFlightEntry;
        ProcessingSession(String folderId) {
            this.folderId = folderId;
            pendingFolders.add(new FolderCursor(folderId));
            visitedFolders.add(folderId);
        }
        void clearInFlight() { inFlightFolder = null; inFlightId = null; inFlightEntry = null; }
    }

    static final class FolderCursor {
        final String id;
        List<DriveEntry> entries;
        int index;
        String nextPageToken;
        FolderCursor(String id) { this.id = id; }
    }

    record BatchResult(String folderName, boolean done, boolean hasMore, boolean documentLimit,
                       boolean incompleteSearch, int documentsSeen, boolean timeLimit) {
        BatchResult(String folderName, boolean done, boolean hasMore, boolean documentLimit,
                    boolean incompleteSearch, int documentsSeen) {
            this(folderName, done, hasMore, documentLimit, incompleteSearch, documentsSeen, false);
        }
    }
    private static ResultadoDocumento error(String id, String message, String status) {
        return new ResultadoDocumento(id, null, null, null, status, null, null, List.of(), false, message);
    }
    private static ResultadoDocumento result(DriveProcessingGateway.DriveEntry entry, String status,
            String text, List<cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ReferenciaPagina> pages,
            boolean truncated, String message) {
        return new ResultadoDocumento(entry.id(), entry.name(), entry.mimeType(), entry.size(), status,
                text, null, pages == null ? List.of() : pages, truncated, message);
    }
}
