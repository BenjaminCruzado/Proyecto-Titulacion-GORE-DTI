package cl.gorearaucania.dti.modules.contrato.service;

import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.Carpeta;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.Carpetas;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.Estado;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.Seleccion;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ElementoDrive;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.Miga;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.PaginaContenido;
import cl.gorearaucania.dti.modules.contrato.dto.GoogleDriveDtos.ResultadoProcesamiento;
import cl.gorearaucania.dti.modules.contrato.repository.GoogleDriveCredentialRepository;
import cl.gorearaucania.dti.modules.contrato.repository.GoogleDriveCredentialRepository.Credential;
import jakarta.servlet.http.HttpSession;
import java.net.URI;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.server.ResponseStatusException;

@Service
public class GoogleDriveService implements DriveProcessingGateway {
    private static final String SCOPE = "https://www.googleapis.com/auth/drive.readonly";
    private static final String FOLDER_MIME = "application/vnd.google-apps.folder";
    private static final String SHORTCUT_MIME = "application/vnd.google-apps.shortcut";
    private static final String STATE_KEY = GoogleDriveService.class.getName() + ".states";
    private static final long STATE_TTL_SECONDS = 600;
    private final GoogleDriveCredentialRepository repository;
    private final GoogleDriveTokenCipher cipher;
    private final RestClient http;
    private final GoogleDriveDocumentProcessingService documentProcessor;
    private final SecureRandom random = new SecureRandom();
    private final ConcurrentMap<Integer, CachedAccess> accessTokens = new ConcurrentHashMap<>();
    @Value("${google.drive.client-id:}") private String clientId;
    @Value("${google.drive.client-secret:}") private String clientSecret;
    @Value("${google.drive.redirect-uri}") private String redirectUri;
    @Value("${google.drive.root-folder-id}") private String rootId;
    @Value("${google.drive.processing.max-file-bytes:26214400}") private long maxProcessingFileBytes;
    @Value("${google.drive.processing.max-documents:100}") private int maxProcessingDocuments;
    @Value("${google.drive.processing.max-seconds:45}") private int maxProcessingSeconds;
    @Value("${google.drive.processing.max-extracted-chars:500000}") private long maxExtractedChars;
    @Value("${google.drive.processing.min-pdf-text-chars:40}") private int minPdfTextChars;

    @Autowired
    public GoogleDriveService(GoogleDriveCredentialRepository repository, GoogleDriveTokenCipher cipher,
            GoogleDriveDocumentProcessingService documentProcessor) {
        this(repository, cipher, RestClient.create(), documentProcessor);
    }

    GoogleDriveService(GoogleDriveCredentialRepository repository, GoogleDriveTokenCipher cipher) {
        this(repository, cipher, RestClient.create(), new GoogleDriveDocumentProcessingService(new GoogleDriveDocumentTextExtractor()));
    }

    GoogleDriveService(GoogleDriveCredentialRepository repository, GoogleDriveTokenCipher cipher, RestClient http) {
        this(repository, cipher, http, new GoogleDriveDocumentProcessingService(new GoogleDriveDocumentTextExtractor()));
    }

    GoogleDriveService(GoogleDriveCredentialRepository repository, GoogleDriveTokenCipher cipher, RestClient http,
            GoogleDriveDocumentProcessingService documentProcessor) {
        this.repository = repository; this.cipher = cipher; this.http = http; this.documentProcessor = documentProcessor;
    }

    public ResultadoProcesamiento processFolder(Integer employeeId, String folderId) {
        return documentProcessor.process(this, employeeId, folderId, Math.max(1, Math.min(maxProcessingDocuments, 1000)),
                Math.max(1, Math.min(maxProcessingFileBytes, 104_857_600L)), Math.max(1, Math.min(maxExtractedChars, 500_000)),
                Math.max(0, minPdfTextChars), Duration.ofSeconds(Math.max(1, Math.min(maxProcessingSeconds, 55))), 1000);
    }

    public String startAuthorization(Integer employeeId, HttpSession session) {
        if (blank(clientId) || blank(clientSecret)) throw unavailable("Faltan las credenciales OAuth de Google Drive.");
        String state = randomState();
        synchronized (session) {
            @SuppressWarnings("unchecked") Map<String, PendingState> states = (Map<String, PendingState>) session.getAttribute(STATE_KEY);
            if (states == null) { states = new ConcurrentHashMap<>(); session.setAttribute(STATE_KEY, states); }
            states.entrySet().removeIf(e -> e.getValue().expiresAt() < Instant.now().getEpochSecond());
            states.put(state, new PendingState(employeeId, Instant.now().getEpochSecond() + STATE_TTL_SECONDS));
        }
        String url = "https://accounts.google.com/o/oauth2/v2/auth?client_id=" + enc(clientId)
                + "&redirect_uri=" + enc(redirectUri) + "&response_type=code&scope=" + enc(SCOPE)
                + "&access_type=offline&include_granted_scopes=true&state=" + enc(state);
        boolean needsConsent = repository.find(employeeId).map(c -> !"CONECTADO".equals(c.status())).orElse(true);
        url += "&prompt=" + enc(needsConsent ? "consent select_account" : "select_account");
        return url;
    }

    public void completeAuthorization(Integer employeeId, HttpSession session, String state, String code) {
        PendingState pending = consumeState(session, state, employeeId);
        if (pending == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "La autorización venció o no corresponde a esta sesión. Vuelve a conectar Google Drive.");
        if (blank(code)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Google no devolvió un código de autorización.");
        requireCryptoConfigured();
        Map<String, Object> token = exchangeCode(code);
        String access = string(token.get("access_token"));
        String newRefresh = string(token.get("refresh_token"));
        if (blank(access)) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Google no devolvió acceso a Drive.");
        String email = googleEmail(access);
        if (!isInstitutionalEmail(email)) throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Debes conectar una cuenta institucional @gorearaucania.cl.");
        verifyRootAccess(access);
        String refresh = newRefresh;
        if (blank(refresh)) refresh = repository.find(employeeId).map(c -> cipher.decrypt(c.encryptedRefreshToken())).orElse(null);
        if (blank(refresh)) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                "Google no entregó autorización renovable. Revoca el acceso de la aplicación en tu cuenta y vuelve a intentarlo.");
        byte[] encrypted = newRefresh == null || newRefresh.isBlank() ? new byte[0] : cipher.encrypt(newRefresh);
        repository.save(employeeId, email, encrypted, string(token.getOrDefault("scope", SCOPE)));
        long expires = number(token.get("expires_in"), 3600);
        accessTokens.put(employeeId, new CachedAccess(access, Instant.now().getEpochSecond() + Math.max(60, expires - 60)));
    }

    public void cancelAuthorization(Integer employeeId, HttpSession session, String state) {
        if (consumeState(session, state, employeeId) == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "La autorización venció o no corresponde a esta sesión.");
    }

    public Estado status(Integer employeeId) {
        return repository.find(employeeId).map(c -> new Estado("CONECTADO".equals(c.status()), c.email(), c.status()))
                .orElseGet(() -> new Estado(false, null, "NO_CONECTADO"));
    }

    public Carpetas folders(Integer employeeId, int pageSize, String pageToken) {
        String access = accessToken(employeeId);
        Map<String, Object> root = getFile(access, rootId);
        if (!FOLDER_MIME.equals(root.get("mimeType"))) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "La carpeta institucional configurada no es una carpeta de Google Drive.");
        String driveId = string(root.get("driveId"));
        String q = "'" + rootId.replace("'", "\\'") + "' in parents and trashed = false and mimeType = '" + FOLDER_MIME + "'";
        List<Carpeta> result = new ArrayList<>();
        var pageUri = org.springframework.web.util.UriComponentsBuilder.fromUriString("https://www.googleapis.com/drive/v3/files")
                .queryParam("q", q).queryParam("fields", "files(id,name,mimeType,parents,driveId),nextPageToken")
                .queryParam("pageSize", pageSize).queryParam("supportsAllDrives", true)
                .queryParam("includeItemsFromAllDrives", true);
        if (!blank(driveId)) pageUri.queryParam("corpora", "drive").queryParam("driveId", driveId);
        else pageUri.queryParam("corpora", "user");
        if (!blank(pageToken)) pageUri.queryParam("pageToken", pageToken);
        Map<String, Object> response = driveGet(access, pageUri.build().encode().toUri());
        Object files = response.get("files");
        if (files instanceof List<?> list) for (Object item : list) {
            if (!(item instanceof Map<?, ?> file)) continue;
            String id = string(file.get("id"));
            if (!blank(id) && isDirectChildFolder(file, rootId)) result.add(new Carpeta(id, string(file.get("name"))));
        }
        return new Carpetas(string(root.get("name")), result, string(response.get("nextPageToken")));
    }

    /** Returns one Google Drive page only; every requested folder is proven to descend from the configured root. */
    public PaginaContenido content(Integer employeeId, String requestedFolderId, int pageSize, String pageToken) {
        String access = accessToken(employeeId);
        Map<String, Object> root = getFile(access, rootId);
        if (!FOLDER_MIME.equals(root.get("mimeType"))) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "La carpeta institucional configurada no es una carpeta de Google Drive.");
        String targetId = blank(requestedFolderId) ? rootId : requestedFolderId;
        List<Miga> path = authorizedFolderPath(access, targetId, root);
        Miga current = path.getLast();
        String driveId = string(root.get("driveId"));
        String query = "'" + targetId.replace("'", "\\'") + "' in parents and trashed = false";
        var uri = org.springframework.web.util.UriComponentsBuilder.fromUriString("https://www.googleapis.com/drive/v3/files")
                .queryParam("q", query)
                .queryParam("fields", "files(id,name,mimeType,modifiedTime,size,parents,driveId,shortcutDetails(targetMimeType)),nextPageToken,incompleteSearch")
                .queryParam("pageSize", pageSize).queryParam("orderBy", "folder,name")
                .queryParam("supportsAllDrives", true).queryParam("includeItemsFromAllDrives", true);
        if (!blank(driveId)) uri.queryParam("corpora", "drive").queryParam("driveId", driveId);
        else uri.queryParam("corpora", "user");
        if (!blank(pageToken)) uri.queryParam("pageToken", pageToken);
        Map<String, Object> response = driveGet(access, uri.build().encode().toUri());
        List<ElementoDrive> entries = new ArrayList<>();
        Object files = response.get("files");
        if (files instanceof List<?> list) for (Object item : list) {
            if (item instanceof Map<?, ?> file) entries.add(mapDriveItem(file));
        }
        return new PaginaContenido(current, path, entries, string(response.get("nextPageToken")),
                Boolean.TRUE.equals(response.get("incompleteSearch")));
    }

    @Override
    public Miga validateFolder(Integer employeeId, String folderId, long deadlineNanos) {
        if (blank(folderId)) throw invalidFolder();
        RestClient client = processingClient(deadlineNanos);
        String access = accessToken(employeeId, client);
        Map<String, Object> root = getFile(client, access, rootId);
        if (!isFolder(root)) throw invalidFolder();
        return authorizedFolderPath(client, access, folderId, root).getLast();
    }

    @Override
    public DrivePage listChildren(Integer employeeId, String folderId, String pageToken, int pageSize, long deadlineNanos) {
        RestClient client = processingClient(deadlineNanos);
        String access = accessToken(employeeId, client);
        Map<String, Object> root = getFile(client, access, rootId);
        if (!isFolder(root)) throw invalidFolder();
        authorizedFolderPath(client, access, folderId, root);
        String driveId = string(root.get("driveId"));
        String query = "'" + folderId.replace("'", "\\'") + "' in parents and trashed = false";
        var uri = org.springframework.web.util.UriComponentsBuilder.fromUriString("https://www.googleapis.com/drive/v3/files")
                .queryParam("q", query)
                .queryParam("fields", "files(id,name,mimeType,size,modifiedTime,version,headRevisionId,md5Checksum,parents,capabilities(canDownload)),nextPageToken,incompleteSearch")
                .queryParam("pageSize", pageSize).queryParam("supportsAllDrives", true).queryParam("includeItemsFromAllDrives", true);
        if (!blank(driveId)) uri.queryParam("corpora", "drive").queryParam("driveId", driveId);
        else uri.queryParam("corpora", "user");
        if (!blank(pageToken)) uri.queryParam("pageToken", pageToken);
        Map<String, Object> response = driveGet(client, access, uri.build().encode().toUri());
        List<DriveEntry> entries = new ArrayList<>();
        Object files = response.get("files");
        if (files instanceof List<?> list) for (Object item : list) {
            if (!(item instanceof Map<?, ?> file) || !isDirectChild(file, folderId)) continue;
            Object capabilityValue = file.get("capabilities");
            boolean canDownload = capabilityValue instanceof Map<?, ?> capability
                    && Boolean.TRUE.equals(capability.get("canDownload"));
            entries.add(new DriveEntry(string(file.get("id")), string(file.get("name")), string(file.get("mimeType")),
                    string(file.get("size")), canDownload, string(file.get("modifiedTime")),
                    string(file.get("headRevisionId")) == null ? string(file.get("version")) : string(file.get("headRevisionId")),
                    string(file.get("md5Checksum")),folderId));
        }
        return new DrivePage(entries, string(response.get("nextPageToken")), Boolean.TRUE.equals(response.get("incompleteSearch")));
    }

    @Override
    public DownloadedFile download(Integer employeeId, String parentFolderId, DriveEntry entry,
            long maxBytes, long deadlineNanos) throws DriveProcessingGateway.ProcessingLimitException {
        RestClient client = processingClient(deadlineNanos);
        String access = accessToken(employeeId, client);
        Map<String, Object> root = getFile(client, access, rootId);
        String targetId = entry.id();
        Map<String, Object> metadata = getFile(client, access, targetId);
        if (!targetId.equals(metadata.get("id")) || !isDirectChild(metadata, parentFolderId)
                || !parentIsAuthorized(client, access, parentFolderId, root) || SHORTCUT_MIME.equals(metadata.get("mimeType")))
            throw invalidFolder();
        Object capObj = metadata.get("capabilities");
        boolean canDownload = capObj instanceof Map<?, ?> cap && Boolean.TRUE.equals(cap.get("canDownload"));
        if (!canDownload) throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Google Drive no permite descargar este archivo con la cuenta conectada.");
        String sourceMime = string(metadata.get("mimeType"));
        String downloadMime = exportMime(sourceMime);
        URI uri;
        if (downloadMime == null) {
            uri = URI.create("https://www.googleapis.com/drive/v3/files/" + enc(targetId) + "?alt=media&supportsAllDrives=true");
            downloadMime = sourceMime;
        } else {
            uri = org.springframework.web.util.UriComponentsBuilder.fromUriString("https://www.googleapis.com/drive/v3/files/" + enc(targetId) + "/export")
                    .queryParam("mimeType", downloadMime).build().encode().toUri();
        }
        if (expired(deadlineNanos)) throw new DriveProcessingGateway.ProcessingLimitException("processing timeout");
        Path temporary = null;
        try {
            temporary = Files.createTempFile("gdrive-document-", ".tmp");
            Path target = temporary;
            String actualMime = downloadMime;
            long actualSize = client.get().uri(uri).headers(h -> h.setBearerAuth(access))
                    .exchange((request, response) -> {
                        if (!response.getStatusCode().is2xxSuccessful())
                            throw new ResponseStatusException(response.getStatusCode(), "No se pudo descargar el archivo de Drive.");
                        long contentLength = response.getHeaders().getContentLength();
                        if (contentLength > maxBytes) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
                                "El archivo supera el límite configurado.");
                        try (InputStream input = response.getBody(); OutputStream output = Files.newOutputStream(target)) {
                            byte[] buffer = new byte[8192];
                            long written = 0;
                            int read;
                            while ((read = input.read(buffer)) >= 0) {
                                if (expired(deadlineNanos)) throw new DriveProcessingGateway.ProcessingLimitException("processing timeout");
                                written += read;
                                if (written > maxBytes) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
                                        "El archivo supera el límite configurado.");
                                output.write(buffer, 0, read);
                            }
                            return written;
                        } catch (DriveProcessingGateway.ProcessingLimitException e) { throw e; }
                        catch (IOException e) { throw new IllegalStateException(e); }
                    });
            return new DownloadedFile(temporary, actualMime, actualSize);
        } catch (RuntimeException e) {
            if (temporary != null) try { Files.deleteIfExists(temporary); } catch (IOException ignored) { }
            throw e;
        } catch (DriveProcessingGateway.ProcessingLimitException e) {
            if (temporary != null) try { Files.deleteIfExists(temporary); } catch (IOException ignored) { }
            throw e;
        } catch (IOException e) {
            if (temporary != null) try { Files.deleteIfExists(temporary); } catch (IOException ignored) { }
            throw new IllegalStateException("No se pudo crear el archivo temporal.", e);
        }
    }

    /** Revalidates a discovered entry against current Drive metadata immediately before downstream analysis. */
    public boolean matchesCurrentEntry(Integer employeeId,String selectedFolderId,DriveEntry snapshot,long deadlineNanos){
        RestClient client=processingClient(deadlineNanos);String access=accessToken(employeeId,client);
        Map<String,Object> root=getFile(client,access,rootId);
        if(!isFolder(root))throw invalidFolder();
        authorizedFolderPath(client,access,selectedFolderId,root);
        Map<String,Object> current=getFile(client,access,snapshot.id());
        if(!snapshot.id().equals(string(current.get("id")))||SHORTCUT_MIME.equals(string(current.get("mimeType")))
                ||!java.util.Objects.equals(snapshot.parentFolderId(),firstParent(current)))return false;
        List<Miga> parentPath=authorizedFolderPath(client,access,snapshot.parentFolderId(),root);
        if(parentPath.stream().noneMatch(crumb->selectedFolderId.equals(crumb.id())))return false;
        Object capabilities=current.get("capabilities");
        if(!(capabilities instanceof Map<?,?> cap)||!Boolean.TRUE.equals(cap.get("canDownload")))return false;
        return java.util.Objects.equals(snapshot.size(),string(current.get("size")))
                &&java.util.Objects.equals(snapshot.modifiedTime(),string(current.get("modifiedTime")));
    }

    private static String firstParent(Map<String,Object> metadata){
        Object parents=metadata.get("parents");
        return parents instanceof List<?> list&&!list.isEmpty()?string(list.getFirst()):null;
    }

    private boolean parentIsAuthorized(RestClient client, String access, String parentFolderId, Map<String, Object> root) {
        try { authorizedFolderPath(client, access, parentFolderId, root); return true; }
        catch (RuntimeException e) { return false; }
    }

    private static boolean isDirectChild(Map<?, ?> file, String parentId) {
        return file.get("parents") instanceof List<?> parents && parents.stream().anyMatch(parentId::equals);
    }

    private static String exportMime(String sourceMime) {
        if ("application/vnd.google-apps.document".equals(sourceMime))
            return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        if ("application/vnd.google-apps.spreadsheet".equals(sourceMime)
                || "application/vnd.google-apps.presentation".equals(sourceMime)
                || "application/vnd.google-apps.drawing".equals(sourceMime)) return "application/pdf";
        return null;
    }

    private RestClient processingClient(long deadlineNanos) {
        long remainingNanos = Math.max(1_000_000L, deadlineNanos - System.nanoTime());
        Duration timeout = Duration.ofNanos(Math.min(remainingNanos, Duration.ofSeconds(30).toNanos()));
        var httpClient = java.net.http.HttpClient.newBuilder().connectTimeout(timeout).build();
        var requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(timeout);
        return RestClient.builder().requestFactory(requestFactory).build();
    }

    private static boolean expired(long deadlineNanos) { return System.nanoTime() >= deadlineNanos; }

    private List<Miga> authorizedFolderPath(String access, String folderId, Map<String, Object> root) {
        return authorizedFolderPath(http, access, folderId, root);
    }

    private List<Miga> authorizedFolderPath(RestClient client, String access, String folderId, Map<String, Object> root) {
        Miga rootCrumb = new Miga(rootId, string(root.get("name")));
        if (rootId.equals(folderId)) return List.of(rootCrumb);
        List<Miga> reverse = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        String cursor = folderId;
        Map<String, Object> metadata = null;
        for (int depth = 0; depth < 100 && !rootId.equals(cursor); depth++) {
            if (!seen.add(cursor)) throw invalidFolder();
            if (metadata == null) metadata = getFile(client, access, cursor);
            if (!isFolder(metadata)) throw invalidFolder();
            reverse.add(new Miga(cursor, string(metadata.get("name"))));
            Object parentsObject = metadata.get("parents");
            if (!(parentsObject instanceof List<?> parents) || parents.isEmpty()) throw invalidFolder();
            String next = null;
            Map<String, Object> nextMetadata = null;
            for (Object parent : parents) {
                String parentId = string(parent);
                if (rootId.equals(parentId)) { next = rootId; break; }
                if (!blank(parentId)) {
                    Map<String, Object> parentMetadata = getFile(client, access, parentId);
                    if (isFolder(parentMetadata)) { next = parentId; nextMetadata = parentMetadata; break; }
                }
            }
            if (next == null) throw invalidFolder();
            cursor = next; metadata = nextMetadata;
        }
        if (!rootId.equals(cursor)) throw invalidFolder();
        List<Miga> path = new ArrayList<>();
        path.add(rootCrumb);
        for (int i = reverse.size() - 1; i >= 0; i--) path.add(reverse.get(i));
        return path;
    }

    private static ElementoDrive mapDriveItem(Map<?, ?> file) {
        String mimeType = string(file.get("mimeType"));
        boolean shortcut = SHORTCUT_MIME.equals(mimeType);
        Object shortcutDetails = file.get("shortcutDetails");
        String targetMime = shortcutDetails instanceof Map<?, ?> details ? string(details.get("targetMimeType")) : null;
        return new ElementoDrive(string(file.get("id")), string(file.get("name")), mimeType,
                string(file.get("modifiedTime")), string(file.get("size")), FOLDER_MIME.equals(mimeType),
                shortcut, targetMime);
    }

    private static boolean isFolder(Map<String, Object> file) {
        return FOLDER_MIME.equals(file.get("mimeType"));
    }

    private static ResponseStatusException invalidFolder() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "La carpeta solicitada no pertenece al árbol autorizado de LICITACION.");
    }

    public Seleccion validateSelection(Integer employeeId, String fileId) {
        if (blank(fileId)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecciona una carpeta válida.");
        String access = accessToken(employeeId);
        Map<String, Object> root = getFile(access, rootId);
        if (!FOLDER_MIME.equals(root.get("mimeType"))) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "La carpeta institucional configurada no es una carpeta de Google Drive.");
        Miga selected = authorizedFolderPath(access, fileId, root).getLast();
        return new Seleccion(selected.id(), selected.nombre(), true);
    }

    public void disconnect(Integer employeeId) {
        Credential credential = repository.find(employeeId).orElse(null);
        if (credential != null) {
            try { http.post().uri("https://oauth2.googleapis.com/revoke").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form(Map.of("token", cipher.decrypt(credential.encryptedRefreshToken())))).retrieve().toBodilessEntity(); }
            catch (Exception ignored) { /* La credencial local se invalida siempre aunque Google no responda. */ }
        }
        repository.delete(employeeId);
        accessTokens.remove(employeeId);
    }

    private PendingState consumeState(HttpSession session, String state, Integer employeeId) {
        if (state == null || session == null) return null;
        @SuppressWarnings("unchecked") Map<String, PendingState> states = (Map<String, PendingState>) session.getAttribute(STATE_KEY);
        if (states == null) return null;
        PendingState pending = states.remove(state);
        if (states.isEmpty()) session.removeAttribute(STATE_KEY);
        if (pending == null || pending.expiresAt() < Instant.now().getEpochSecond() || !pending.employeeId().equals(employeeId)) return null;
        return pending;
    }

    private Map<String, Object> exchangeCode(String code) {
        try { return http.post().uri("https://oauth2.googleapis.com/token").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form(Map.of("code", code, "client_id", clientId, "client_secret", clientSecret,
                        "redirect_uri", redirectUri, "grant_type", "authorization_code")))
                .retrieve().body(Map.class); }
        catch (Exception e) { throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "No fue posible completar la autorización con Google."); }
    }

    private String googleEmail(String access) {
        Map<String, Object> about = driveGet(access, URI.create("https://www.googleapis.com/drive/v3/about?fields=user(emailAddress)"));
        Object user = about.get("user");
        return user instanceof Map<?, ?> map ? string(map.get("emailAddress")) : null;
    }

    private void verifyRootAccess(String access) {
        Map<String, Object> root = getFile(access, rootId);
        if (!FOLDER_MIME.equals(root.get("mimeType"))) throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "La cuenta no tiene acceso a la carpeta institucional LICITACION.");
    }

    private Map<String, Object> getFile(String access, String id) {
        return getFile(http, access, id);
    }

    private Map<String, Object> getFile(RestClient client, String access, String id) {
        String url = "https://www.googleapis.com/drive/v3/files/" + enc(id)
                + "?fields=id,name,mimeType,size,modifiedTime,parents,driveId,shortcutDetails,capabilities(canDownload),trashed&supportsAllDrives=true";
        return driveGet(client, access, URI.create(url));
    }

    private Map<String, Object> driveGet(String access, URI uri) {
        return driveGet(http, access, uri);
    }

    private Map<String, Object> driveGet(RestClient client, String access, URI uri) {
        try { return client.get().uri(uri).headers(h -> h.setBearerAuth(access)).retrieve().body(Map.class); }
        catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 401) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "La conexión Google Drive requiere reconexión.");
            if (e.getStatusCode().value() == 403 || e.getStatusCode().value() == 404)
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "La cuenta institucional no tiene acceso a LICITACION o a la carpeta solicitada.");
            if (e.getStatusCode().value() == 429) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Google Drive está recibiendo muchas consultas. Vuelve a intentarlo en un momento.");
            if (e.getStatusCode().value() == 400) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Google Drive rechazó la consulta o el marcador de paginación. Vuelve a cargar esta carpeta.");
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Google Drive no pudo completar la consulta.");
        } catch (Exception e) { throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "No fue posible consultar Google Drive."); }
    }

    private String accessToken(Integer employeeId) {
        return accessToken(employeeId, http);
    }

    private String accessToken(Integer employeeId, RestClient tokenClient) {
        Credential credential = repository.find(employeeId).orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                "Conecta tu cuenta institucional de Google Drive para continuar."));
        if (!"CONECTADO".equals(credential.status())) throw new ResponseStatusException(HttpStatus.CONFLICT,
                "La conexión Google Drive requiere reconexión.");
        CachedAccess cached = accessTokens.get(employeeId);
        if (cached != null && cached.expiresAt() > Instant.now().getEpochSecond()) return cached.value();
        String refresh = cipher.decrypt(credential.encryptedRefreshToken());
        try {
            Map<String, Object> token = tokenClient.post().uri("https://oauth2.googleapis.com/token").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form(Map.of("client_id", clientId, "client_secret", clientSecret, "refresh_token", refresh, "grant_type", "refresh_token")))
                    .retrieve().body(Map.class);
            String value = string(token.get("access_token"));
            if (blank(value)) throw new IllegalStateException();
            accessTokens.put(employeeId, new CachedAccess(value, Instant.now().getEpochSecond() + Math.max(60, number(token.get("expires_in"),3600)-60)));
            return value;
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 400 || e.getStatusCode().value() == 401) {
                repository.requireReconnect(employeeId); accessTokens.remove(employeeId);
                throw new ResponseStatusException(HttpStatus.CONFLICT, "La autorización Google Drive venció o fue revocada. Reconecta la cuenta.");
            }
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Google no pudo renovar el acceso temporal a Drive.");
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "No fue posible renovar el acceso temporal a Drive.");
        }
    }

    private void requireCryptoConfigured() { cipher.encrypt("configuration-check"); }
    static boolean isInstitutionalEmail(String email) {
        if (blank(email)) return false;
        int at = email.lastIndexOf('@');
        return at > 0 && "gorearaucania.cl".equalsIgnoreCase(email.substring(at + 1));
    }
    static boolean isDirectChildFolder(Map<?, ?> file, String rootId) {
        Object mimeType = file.get("mimeType");
        return FOLDER_MIME.equals(mimeType) && !SHORTCUT_MIME.equals(mimeType)
                && file.get("parents") instanceof List<?> parents && parents.stream().anyMatch(rootId::equals);
    }
    private static LinkedMultiValueMap<String, String> form(Map<String, String> values) {
        LinkedMultiValueMap<String, String> form = new LinkedMultiValueMap<>(); values.forEach(form::add); return form;
    }
    private String randomState() { byte[] bytes = new byte[32]; random.nextBytes(bytes); return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes); }
    private static String enc(String value) { return java.net.URLEncoder.encode(value, StandardCharsets.UTF_8); }
    private static boolean blank(String value) { return value == null || value.isBlank(); }
    private static String string(Object value) { return value == null ? null : String.valueOf(value); }
    private static long number(Object value, long fallback) { try { return Long.parseLong(String.valueOf(value)); } catch (Exception e) { return fallback; } }
    private static ResponseStatusException unavailable(String message) { return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, message); }
    private record PendingState(Integer employeeId, long expiresAt) {}
    private record CachedAccess(String value, long expiresAt) {}
}
