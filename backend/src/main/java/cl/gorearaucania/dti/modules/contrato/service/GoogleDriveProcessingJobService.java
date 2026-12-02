package cl.gorearaucania.dti.modules.contrato.service;

import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.EstadoTrabajo;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.PaginaResultadosTrabajo;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ReferenciaPagina;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ResultadoDocumento;
import cl.gorearaucania.dti.modules.contrato.service.DriveProcessingGateway.DriveEntry;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.beans.factory.annotation.Autowired;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** In-memory, owner-scoped processing jobs. No extracted content is persisted to the database. */
@Service
public class GoogleDriveProcessingJobService {
    private static final long JOB_TTL_SECONDS = 2 * 60 * 60;
    private final GoogleDriveService drive;
    private final GoogleDriveDocumentProcessingService processor;
    private final ExpedienteDocumentStore documentStore;
    private final ExpedienteMaintenanceGate maintenanceGate;
    private final ThreadPoolExecutor executor;
    private final Map<String, Job> jobs = new ConcurrentHashMap<>();
    private final AtomicLong retainedCharacters = new AtomicLong();
    private final int maxDocuments;
    private final long maxFileBytes;
    private final long maxTextCharsPerDocument;
    private final int minPdfTextChars;
    private final int maxProcessingSeconds;
    private final int pageSize;
    private final int maxBatchDocuments;
    private final long maxJobResultChars;
    private final long maxAllResultChars;
    private final int maxRetainedJobs;
    private final int maxConcurrentJobs;

    @Autowired
    public GoogleDriveProcessingJobService(GoogleDriveService drive, GoogleDriveDocumentProcessingService processor,
            ExpedienteDocumentStore documentStore,
            @Value("${google.drive.processing.max-documents:100}") int maxDocuments,
            @Value("${google.drive.processing.max-file-bytes:26214400}") long maxFileBytes,
            @Value("${google.drive.processing.max-extracted-chars:500000}") long maxTextCharsPerDocument,
            @Value("${google.drive.processing.min-pdf-text-chars:40}") int minPdfTextChars,
            @Value("${google.drive.processing.max-seconds:45}") int maxProcessingSeconds,
            @Value("${google.drive.processing.page-size:1000}") int pageSize,
            @Value("${google.drive.processing.max-documents-per-batch:10}") int maxBatchDocuments,
            @Value("${google.drive.processing.max-result-chars-per-job:2000000}") long maxJobResultChars,
            @Value("${google.drive.processing.max-result-chars-total:10000000}") long maxAllResultChars,
            @Value("${google.drive.processing.max-retained-jobs:50}") int maxRetainedJobs,
            @Value("${google.drive.processing.max-concurrent-jobs:1}") int maxConcurrentJobs,
            @Value("${google.drive.processing.job-queue-capacity:8}") int jobQueueCapacity,
            ExpedienteMaintenanceGate maintenanceGate) {
        this.drive = drive;
        this.processor = processor;
        this.documentStore = documentStore;
        this.maintenanceGate = maintenanceGate;
        this.maxDocuments = clamp(maxDocuments, 1, 1000);
        this.maxFileBytes = clamp(maxFileBytes, 1, 104_857_600L);
        this.maxTextCharsPerDocument = clamp(maxTextCharsPerDocument, 1, 500_000L);
        this.minPdfTextChars = Math.max(0, minPdfTextChars);
        this.maxProcessingSeconds = clamp(maxProcessingSeconds, 1, 55);
        this.pageSize = clamp(pageSize, 1, 1000);
        this.maxBatchDocuments = clamp(maxBatchDocuments, 1, 100);
        this.maxJobResultChars = clamp(maxJobResultChars, 1, 20_000_000L);
        this.maxAllResultChars = clamp(maxAllResultChars, 1, 50_000_000L);
        this.maxRetainedJobs = clamp(maxRetainedJobs, 1, 500);
        this.maxConcurrentJobs = clamp(maxConcurrentJobs, 1, 2);
        int queueCapacity = clamp(jobQueueCapacity, 1, 100);
        this.executor = new ThreadPoolExecutor(this.maxConcurrentJobs, this.maxConcurrentJobs, 30, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(queueCapacity), task -> {
                    Thread thread = new Thread(task, "google-drive-processing");
                    thread.setDaemon(true);
                    return thread;
                }, new ThreadPoolExecutor.AbortPolicy());
    }

    public GoogleDriveProcessingJobService(GoogleDriveService drive, GoogleDriveDocumentProcessingService processor,
            int maxDocuments,long maxFileBytes,long maxTextCharsPerDocument,int minPdfTextChars,int maxProcessingSeconds,
            int pageSize,int maxBatchDocuments,long maxJobResultChars,long maxAllResultChars,int maxRetainedJobs,
            int maxConcurrentJobs,int jobQueueCapacity) {
        this(drive,processor,null,maxDocuments,maxFileBytes,maxTextCharsPerDocument,minPdfTextChars,maxProcessingSeconds,
                pageSize,maxBatchDocuments,maxJobResultChars,maxAllResultChars,maxRetainedJobs,maxConcurrentJobs,jobQueueCapacity,
                new ExpedienteMaintenanceGate());
    }

    public EstadoTrabajo start(Integer employeeId, String folderId) {
      try(var write=maintenanceGate.enterWrite()) {
        if (drive.status(employeeId).conectado() == false)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Conecta Google Drive antes de iniciar el procesamiento.");
        String selectedName=null;
        if(documentStore!=null){
            var selection=drive.validateSelection(employeeId,folderId);
            selectedName=selection.nombre();
            documentStore.registerFolder(employeeId,folderId,selectedName);
        }
        pruneExpiredAndMakeRoom();
        synchronized (jobs) {
            boolean existing = jobs.values().stream().anyMatch(job -> job.ownerId == employeeId && !terminal(job.state));
            if (existing) throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Ya existe un procesamiento activo o pendiente para este funcionario.");
            if (jobs.size() >= maxRetainedJobs) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Se alcanzó el máximo de trabajos temporales retenidos.");
            String id = UUID.randomUUID().toString();
            if(documentStore!=null)documentStore.beginSync(employeeId,folderId,UUID.fromString(id));
            Job job = new Job(id, employeeId, folderId);
            job.folderName=selectedName;
            jobs.put(id, job);
            submit(job);
            return snapshot(job);
        }
      }
    }

    public EstadoTrabajo status(Integer employeeId, String jobId) { return snapshot(requireOwner(employeeId, jobId)); }

    /** Performs a live metadata and folder-membership check; false fails closed before IA or consolidation. */
    public boolean matchesCurrentDriveEntry(Integer employeeId,String folderId,UUID syncId,String fileId){
        DriveEntry entry=null;
        Job job=jobs.get(syncId.toString());
        if(job!=null&&job.ownerId.equals(employeeId)&&job.folderId.equals(folderId))entry=job.entries.get(fileId);
        if(entry==null&&documentStore!=null)entry=documentStore.currentDriveEntry(employeeId,folderId,syncId,fileId);
        if(entry==null)return false;
        return drive.matchesCurrentEntry(employeeId,folderId,entry,System.nanoTime()+Duration.ofSeconds(15).toNanos());
    }

    public PaginaResultadosTrabajo documents(Integer employeeId, String jobId, int page, int size) {
        Job job = requireOwner(employeeId, jobId);
        int safePage = Math.max(0, page);
        int safeSize = clamp(size, 1, 100);
        synchronized (job) {
            List<ResultadoDocumento> ordered = new ArrayList<>(job.documents.values());
            int from = (int) Math.min(ordered.size(), (long) safePage * safeSize);
            int to = Math.min(ordered.size(), from + safeSize);
            return new PaginaResultadosTrabajo(job.id, safePage, safeSize, ordered.size(), List.copyOf(ordered.subList(from, to)));
        }
    }

    /** True for queued, running, or cancelling jobs, including workers finishing after cancellation. */
    public boolean hasActiveJobs() {
        synchronized (jobs) {
            return jobs.values().stream().anyMatch(job -> job.workerRunning || !terminal(job.state));
        }
    }

    /** Drops completed in-memory extraction payloads after the database reset has committed. */
    public void clearCompletedJobs() {
        synchronized (jobs) {
            jobs.values().stream().filter(job -> terminal(job.state) && !job.workerRunning).toList().forEach(this::remove);
        }
    }

    /** Full, owner-scoped completed extraction snapshot for the downstream RF-CON-01 analysis. */
    public List<ResultadoDocumento> analysisDocuments(Integer employeeId, String jobId) {
        Job job = requireOwner(employeeId, jobId);
        synchronized (job) {
            if (!job.discoveryComplete || !terminal(job.state))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Espera a que termine la extracción antes de iniciar el análisis.");
            if(documentStore!=null){
                UUID syncId;try{syncId=UUID.fromString(jobId);}catch(IllegalArgumentException e){throw new ResponseStatusException(HttpStatus.CONFLICT,"El snapshot de extracción no es válido.");}
                return documentStore.loadForAnalysisSnapshot(employeeId,job.folderId,syncId);
            }
            return List.copyOf(job.documents.values());
        }
    }

    public EstadoTrabajo resume(Integer employeeId, String jobId) {
      try(var write=maintenanceGate.enterWrite()) {
        Job job = requireOwner(employeeId, jobId);
        synchronized (job) {
            if (job.documentLimitReached) throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "El trabajo alcanzó el máximo de documentos. Inicia otro trabajo desde una subcarpeta.");
            if (!("PAUSADO".equals(job.state) || "ERROR".equals(job.state) || "CANCELADO".equals(job.state)))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "El trabajo no se puede reanudar en su estado actual.");
            if (job.workerRunning) throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "El lote cancelado todavía está terminando. Espera un momento y vuelve a reanudarlo.");
            if (job.session.inFlightId != null) {
                ResultadoDocumento inFlight = job.documents.get(job.session.inFlightId);
                if (inFlight == null || retryable(inFlight.estado())) {
                    if (inFlight != null) {
                        job.documents.put(inFlight.id(), new ResultadoDocumento(inFlight.id(), inFlight.nombre(), inFlight.tipoMime(),
                                inFlight.tamanoBytes(), "PROCESANDO", inFlight.texto(), inFlight.cantidadPaginas(),
                                inFlight.paginas(), inFlight.textoTruncado(), "Se reanudará desde la última página completada.",
                                inFlight.paginaSiguiente() == null ? 1 : inFlight.paginaSiguiente(), "REINTENTO",
                                inFlight.huellaContenido(), inFlight.duracionMillis()));
                    }
                    // The entry and Drive cursor remain in the in-memory session; the next batch resumes that file.
                }
                else if (!"PROCESANDO".equals(inFlight.estado())) job.session.clearInFlight();
            }
            job.cancelRequested = false;
            job.state = "EN_COLA";
            job.message = "El trabajo se reanudó y omitirá los documentos ya completados.";
            job.updatedAt = Instant.now();
            submit(job);
            return snapshot(job);
        }
      }
    }

    public EstadoTrabajo cancel(Integer employeeId, String jobId) {
        Job job = requireOwner(employeeId, jobId);
        synchronized (job) {
            if (terminal(job.state) && !"PAUSADO".equals(job.state)) return snapshot(job);
            job.cancelRequested = true;
            Future<?> future = job.future;
            if (future != null) future.cancel(true);
            job.state = "CANCELADO";
            job.message = "El trabajo se canceló. Los documentos ya completados se conservaron temporalmente.";
            job.updatedAt = Instant.now();
            return snapshot(job);
        }
    }

    private void submit(Job job) {
        try { job.future = executor.submit(() -> run(job)); }
        catch (RejectedExecutionException e) {
            job.state = "ERROR";
            job.message = "La cola de procesamiento está ocupada. Intenta reanudar el trabajo más tarde.";
            job.updatedAt = Instant.now();
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, job.message);
        }
    }

    private void run(Job job) {
        synchronized (job) {
            if (job.cancelRequested || job.workerRunning) return;
            job.workerRunning = true;
            job.state = "EN_PROCESO";
            job.message = "Recorriendo la carpeta y procesando documentos localmente.";
            job.updatedAt = Instant.now();
        }
        boolean reschedule = false;
        try {
            var result = processor.processBatch(drive, job.ownerId, job.session, maxDocuments, maxFileBytes,
                    maxTextCharsPerDocument, minPdfTextChars, Duration.ofSeconds(maxProcessingSeconds), pageSize,
                    maxBatchDocuments, listener(job));
            boolean traversalIncomplete;
            synchronized(job){job.incompleteSearch|=result.incompleteSearch();traversalIncomplete=job.incompleteSearch;}
            boolean traversalComplete=result.done()&&!job.documentLimitReached&&!result.documentLimit()&&!result.timeLimit();
            if(documentStore!=null&&result.done())documentStore.finishSync(job.ownerId,job.folderId,UUID.fromString(job.id),traversalComplete,traversalIncomplete,List.copyOf(job.entries.keySet()));
            synchronized (job) {
                if (job.cancelRequested) return;
                job.folderName = result.folderName();
                job.documentLimitReached |= result.documentLimit();
                job.timeLimitReached |= result.timeLimit();
                job.incompleteSearch = traversalIncomplete;
                if (job.documentLimitReached) {
                    job.state = "PAUSADO";
                    job.message = "Se alcanzó el máximo de documentos de este trabajo.";
                } else if (result.done()) {
                    job.state = "COMPLETADO";
                    job.discoveryComplete = true;
                    job.message = "El procesamiento terminó.";
                } else {
                    job.state = "EN_COLA";
                    job.message = result.timeLimit()
                            ? "Se completó el tiempo de este lote; el trabajo continuará en el siguiente lote."
                            : "Lote completado; el trabajo continuará con los documentos pendientes.";
                    reschedule = true;
                }
                job.updatedAt = Instant.now();
            }
        } catch (RuntimeException e) {
            if(documentStore!=null){try{documentStore.finishSync(job.ownerId,job.folderId,UUID.fromString(job.id),false,true,List.copyOf(job.entries.keySet()));}catch(RuntimeException ignored){}}
            synchronized (job) {
                if (!job.cancelRequested) {
                    job.state = "ERROR";
                    job.message = "No se pudo completar este lote. Puedes reanudar el trabajo.";
                    job.updatedAt = Instant.now();
                }
            }
        } finally {
            synchronized (job) {
                job.workerRunning = false;
                if (reschedule && !job.cancelRequested) {
                    try { submit(job); }
                    catch (RuntimeException ignored) { /* submit records the bounded-queue failure on the job */ }
                }
            }
        }
    }

    private GoogleDriveDocumentProcessingService.ProgressListener listener(Job job) {
        return new GoogleDriveDocumentProcessingService.ProgressListener() {
            @Override public boolean isCompleted(String fileId) {
                synchronized (job) {
                    ResultadoDocumento existing = job.documents.get(fileId);
                    return existing != null && !retryable(existing.estado())
                            && !List.of("PENDIENTE", "DESCARGANDO", "EXTRAYENDO", "OCR", "PROCESANDO").contains(existing.estado());
                }
            }
            @Override public boolean isCompleted(DriveEntry entry) {
                synchronized(job){
                    ResultadoDocumento current=job.documents.get(entry.id());
                    if(current!=null&&!retryable(current.estado())&&!List.of("PENDIENTE","DESCARGANDO","EXTRAYENDO","OCR","PROCESANDO").contains(current.estado()))return true;
                    if(documentStore==null)return false;
                    ResultadoDocumento cached=documentStore.cached(job.ownerId,job.folderId,UUID.fromString(job.id),entry);
                    if(cached==null)return false;
                    if(current!=null)releaseText(job,current);
                    ResultadoDocumento bounded=limitResult(job,cached);
                    job.documents.put(entry.id(),bounded);long cost=textCost(bounded);job.retainedChars+=cost;retainedCharacters.addAndGet(cost);
                    documentStore.recordCacheReuse(job.ownerId,job.folderId,UUID.fromString(job.id),cached);
                    job.updatedAt=Instant.now();return true;
                }
            }
            @Override public void discovered(DriveEntry entry) {
                if(documentStore!=null)documentStore.markDiscovered(job.ownerId,job.folderId,UUID.fromString(job.id),entry);
                synchronized (job) {
                    job.entries.put(entry.id(),entry);
                    job.documents.putIfAbsent(entry.id(), new ResultadoDocumento(entry.id(), entry.name(), entry.mimeType(),
                            entry.size(), "PENDIENTE", null, null, List.of(), false, null));
                    job.updatedAt = Instant.now();
                }
            }
            @Override public void status(DriveEntry entry, String state) {
                synchronized (job) {
                    ResultadoDocumento current = job.documents.get(entry.id());
                    job.documents.put(entry.id(), new ResultadoDocumento(entry.id(), entry.name(), entry.mimeType(), entry.size(),
                            state, current == null ? null : current.texto(), current == null ? null : current.cantidadPaginas(),
                            current == null ? List.of() : current.paginas(), current != null && current.textoTruncado(),
                            current == null ? null : current.mensajeError(), current == null ? null : current.paginaSiguiente(),
                            current == null ? null : current.faseError(), current == null ? null : current.huellaContenido(),
                            current == null ? null : current.duracionMillis()));
                    job.updatedAt = Instant.now();
                }
            }
            @Override public void result(ResultadoDocumento result) {
                synchronized (job) {
                    DriveEntry entry=job.entries.get(result.id());
                    if(entry!=null) result=new ResultadoDocumento(result.id(),result.nombre(),result.tipoMime(),result.tamanoBytes(),result.estado(),
                            result.texto(),result.cantidadPaginas(),result.paginas(),result.textoTruncado(),result.mensajeError(),result.paginaSiguiente(),
                            result.faseError(),result.huellaContenido(),result.duracionMillis(),entry.modifiedTime(),entry.revisionId(),entry.md5Checksum(),
                            result.fechaDescarga(),result.fechaExtraccion());
                    ResultadoDocumento old = job.documents.get(result.id());
                    if (old != null) releaseText(job, old);
                    ResultadoDocumento bounded = limitResult(job, result);
                    job.documents.put(result.id(), bounded);
                    if(documentStore!=null)documentStore.save(job.ownerId,job.folderId,UUID.fromString(job.id),result);
                    long cost = textCost(bounded);
                    job.retainedChars += cost;
                    retainedCharacters.addAndGet(cost);
                    job.updatedAt = Instant.now();
                }
            }
            @Override public ResultadoDocumento currentResult(String fileId) {
                synchronized (job) { return job.documents.get(fileId); }
            }
            @Override public boolean cancelled() { return job.cancelRequested || Thread.currentThread().isInterrupted(); }
            @Override public void folderError(String folderId, String message) {
                synchronized (job) {
                    job.incompleteSearch = true;
                    job.message = message;
                    job.updatedAt = Instant.now();
                }
            }
        };
    }

    private ResultadoDocumento limitResult(Job job, ResultadoDocumento result) {
        long available = Math.max(0, Math.min(maxJobResultChars - job.retainedChars,
                maxAllResultChars - retainedCharacters.get()));
        long originalCost = textCost(result);
        if (originalCost <= available) return result;
        int left = (int) Math.min(Integer.MAX_VALUE, available);
        String text = take(result.texto(), left);
        left -= text == null ? 0 : text.length();
        List<ReferenciaPagina> pages = new ArrayList<>(result.paginas().size());
        for (ReferenciaPagina page : result.paginas()) {
            String pageText = take(page.texto(), left);
            left -= pageText == null ? 0 : pageText.length();
            pages.add(new ReferenciaPagina(page.pagina(), pageText, page.origen(), page.estado(), page.mensajeError(),
                    page.faseError(), page.duracionMillis()));
        }
        String message = "El texto se truncó para respetar el límite de memoria temporal.";
        if (result.mensajeError() != null) message += " " + result.mensajeError();
        return new ResultadoDocumento(result.id(), result.nombre(), result.tipoMime(), result.tamanoBytes(), result.estado(),
                text, result.cantidadPaginas(), List.copyOf(pages), true, message, result.paginaSiguiente(), result.faseError(),
                result.huellaContenido(), result.duracionMillis(),result.fechaModificacionDrive(),result.revisionDrive(),result.md5Drive(),
                result.fechaDescarga(),result.fechaExtraccion());
    }

    private static String take(String value, int limit) { return value == null ? null : value.substring(0, Math.min(value.length(), Math.max(0, limit))); }
    private static long textCost(ResultadoDocumento result) {
        long cost = result.texto() == null ? 0 : result.texto().length();
        for (ReferenciaPagina page : result.paginas()) if (page.texto() != null) cost += page.texto().length();
        return cost;
    }
    private void releaseText(Job job, ResultadoDocumento old) {
        long cost = textCost(old);
        job.retainedChars = Math.max(0, job.retainedChars - cost);
        retainedCharacters.updateAndGet(value -> Math.max(0, value - cost));
    }

    private Job requireOwner(Integer employeeId, String jobId) {
        Job job = jobs.get(jobId);
        if (job == null || !job.ownerId.equals(employeeId))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No existe un trabajo de procesamiento disponible.");
        return job;
    }

    private EstadoTrabajo snapshot(Job job) {
        synchronized (job) {
            int discovered = job.documents.size();
            int completed = (int) job.documents.values().stream().filter(document -> !List.of("PENDIENTE", "DESCARGANDO", "EXTRAYENDO", "OCR", "PROCESANDO").contains(document.estado())).count();
            int pending = discovered - completed;
            Integer percent = job.discoveryComplete ? 100 : (discovered == 0 ? 0 : Math.min(99, (int) Math.floor(100.0 * completed / discovered)));
            return new EstadoTrabajo(job.id, job.state, job.folderId, job.folderName, discovered, completed, pending,
                    percent, job.discoveryComplete, job.documentLimitReached, job.timeLimitReached,
                    job.incompleteSearch, job.message, job.updatedAt.toString());
        }
    }

    private void pruneExpiredAndMakeRoom() {
        Instant cutoff = Instant.now().minusSeconds(JOB_TTL_SECONDS);
        synchronized (jobs) {
            for (Job job : jobs.values()) if (terminal(job.state) && job.updatedAt.isBefore(cutoff)) remove(job);
            if (jobs.size() >= maxRetainedJobs) jobs.values().stream().filter(job -> terminal(job.state))
                    .min(Comparator.comparing(job -> job.updatedAt)).ifPresent(this::remove);
        }
    }

    @PreDestroy
    public void shutdown() { executor.shutdownNow(); }
    private void remove(Job job) {
        if (jobs.remove(job.id, job)) synchronized (job) {
            for (ResultadoDocumento result : job.documents.values()) releaseText(job, result);
            job.documents.clear();
        }
    }
    private static boolean retryable(String state) { return List.of("ERROR", "TIEMPO_AGOTADO", "ERROR_OCR").contains(state); }
    private static boolean terminal(String state) { return List.of("COMPLETADO", "PAUSADO", "CANCELADO", "ERROR").contains(state); }
    private static int clamp(int value, int min, int max) { return Math.max(min, Math.min(max, value)); }
    private static long clamp(long value, long min, long max) { return Math.max(min, Math.min(max, value)); }

    private static final class Job {
        final String id;
        final Integer ownerId;
        final String folderId;
        final GoogleDriveDocumentProcessingService.ProcessingSession session;
        final LinkedHashMap<String, ResultadoDocumento> documents = new LinkedHashMap<>();
        final Map<String,DriveEntry> entries = new ConcurrentHashMap<>();
        volatile String state = "EN_COLA";
        volatile Instant updatedAt = Instant.now();
        volatile Future<?> future;
        volatile boolean cancelRequested;
        volatile boolean workerRunning;
        volatile boolean discoveryComplete;
        volatile boolean documentLimitReached;
        volatile boolean timeLimitReached;
        volatile boolean incompleteSearch;
        volatile String folderName;
        volatile String message = "El trabajo está en cola.";
        long retainedChars;
        Job(String id, Integer ownerId, String folderId) {
            this.id = id; this.ownerId = ownerId; this.folderId = folderId;
            this.session = new GoogleDriveDocumentProcessingService.ProcessingSession(folderId);
        }
    }
}
