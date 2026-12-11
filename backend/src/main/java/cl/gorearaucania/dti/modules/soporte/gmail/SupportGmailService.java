package cl.gorearaucania.dti.modules.soporte.gmail;

import jakarta.mail.Message.RecipientType;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class SupportGmailService {
    private static final String SUPPORT_SENDER_DISPLAY_NAME = "PRUEBA Mesa de Soporte";
    private static final Logger LOG = LoggerFactory.getLogger(SupportGmailService.class);
    private static final String SEND_SCOPE = "https://www.googleapis.com/auth/gmail.send";
    private static final String READ_SCOPE = "https://www.googleapis.com/auth/gmail.readonly";
    private static final String MODIFY_SCOPE = "https://www.googleapis.com/auth/gmail.modify";
    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String TOKEN_INFO_URL = "https://oauth2.googleapis.com/tokeninfo";
    private static final String API = "https://gmail.googleapis.com/gmail/v1/users/me";
    private static final String PENDING_LABEL = "MesaSoporte/Pendiente";
    private static final List<String> SUPPORT_LABELS = List.of(PENDING_LABEL,"MesaSoporte/Procesado","MesaSoporte/Resuelto","MesaSoporte/Descartado");
    private static final List<String> DIAGNOSTIC_SYSTEM_LABELS = List.of("SENT", "INBOX", "SPAM");
    private static final Set<String> DIAGNOSTIC_MESSAGE_IDS = Set.of(
            "1a26174610a47143", "1a2617b64dd5541e", "1a2614ec12a9913c", "1a2616edbcec96a6",
            "1a2616f5529182cf", "1a2617340fb217a2", "1a260d4017e43964", "1a26122107c7407b",
            "1a26124e3d04bcff", "1a261228afafc328", "1a26122c8c6f07c8", "1a260dc9358af56d",
            "1a260ee0384ea660", "1a260eab7e33189d", "1a260eaf6625081f", "1a260ec5eec84d5d",
            "1a260de21df31603", "1a260ea3c9d515a1", "1a260fd2fe636089", "1a26066efa543f04",
            "1a25beae9c019626", "1a2601ae0f2d740a", "1a2604038cef614d", "1a26025949f374f9",
            "1a25de50f20126eb");
    private static final long STATE_TTL_MILLIS = 300_000L;
    private final SupportGmailProperties properties;
    private final SupportGmailRepository repository;
    private final SupportGmailTokenCipher cipher;
    private final RestClient http;
    private final SecureRandom random = new SecureRandom();
    private final ConcurrentHashMap<String, Long> states = new ConcurrentHashMap<>();
    private final GmailMessageParser parser = new GmailMessageParser();
    private volatile CachedAccess cachedAccess;
    private volatile CachedLabels cachedLabels;

    @Autowired
    public SupportGmailService(SupportGmailProperties properties, SupportGmailRepository repository,
            SupportGmailTokenCipher cipher) {
        this(properties, repository, cipher, RestClient.create());
    }

    SupportGmailService(SupportGmailProperties properties, SupportGmailRepository repository,
            SupportGmailTokenCipher cipher, RestClient http) {
        this.properties = properties; this.repository = repository; this.cipher = cipher; this.http = http;
    }

    public String authorizationUrl() {
        requireEnabled(); requireConfiguration();
        byte[] nonce = new byte[32]; random.nextBytes(nonce);
        String state = Base64.getUrlEncoder().withoutPadding().encodeToString(nonce);
        long now = System.currentTimeMillis();
        states.entrySet().removeIf(entry -> entry.getValue() < now);
        states.put(state, now + STATE_TTL_MILLIS);
        return UriComponentsBuilder.fromUriString("https://accounts.google.com/o/oauth2/v2/auth")
                .queryParam("client_id", properties.clientId()).queryParam("redirect_uri", properties.redirectUri())
                .queryParam("response_type", "code").queryParam("access_type", "offline")
                .queryParam("prompt", "consent").queryParam("scope", READ_SCOPE + " " + SEND_SCOPE + " " + MODIFY_SCOPE)
                .queryParam("state", state).build().encode().toUriString();
    }

    public void acceptAuthorization(String code, String state) {
        consumeState(state); requireEnabled(); requireConfiguration();
        Map<?, ?> tokens = http.post().uri(TOKEN_URL).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form(Map.of("code", code, "client_id", properties.clientId(), "client_secret", properties.clientSecret(),
                        "redirect_uri", properties.redirectUri(), "grant_type", "authorization_code")))
                .retrieve().body(Map.class);
        String access = tokens == null ? null : text(tokens.get("access_token"));
        if (access == null || access.isBlank()) throw unavailable("Google no devolvió una credencial de acceso.");
        String actualMailbox = mailboxProfile(access);
        if (!actualMailbox.equalsIgnoreCase(properties.mailbox())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "La cuenta autorizada no coincide con SUPPORT_GMAIL_MAILBOX.");
        }
        if (!grantedScope(tokens, access, MODIFY_SCOPE)) throw unavailable(
                "Google no confirmó el permiso gmail.modify; la credencial vigente se conserva sin cambios.");
        String refresh = tokens.get("refresh_token") == null ? null : text(tokens.get("refresh_token"));
        if (refresh == null || refresh.isBlank()) throw unavailable(
                "Google confirmó el scope, pero no entregó un refresh token nuevo. La credencial vigente se conserva; vuelve a autorizar con consentimiento.");
        repository.save(actualMailbox, cipher.encrypt(refresh));
        cachedAccess = new CachedAccess(access, expiry(tokens));
    }

    public void cancelAuthorization(String state) { consumeState(state); }

    public List<GmailMessageParser.Message> readRecent(int limit) {
        requireEnabled();
        try {
            Map<?, ?> listing = http.get().uri(UriComponentsBuilder.fromUriString(API + "/messages")
                    .queryParam("labelIds", "INBOX").queryParam("maxResults", limit).build().encode().toUri())
                    .headers(h -> h.setBearerAuth(accessToken())).retrieve().body(Map.class);
            List<GmailMessageParser.Message> result = new ArrayList<>();
            if (listing == null || !(listing.get("messages") instanceof List<?> messages)) return result;
            for (Object value : messages) {
                String id = text(((Map<?, ?>) value).get("id"));
                if (id == null || id.isBlank()) continue;
                Map<?, ?> message = http.get().uri(API + "/messages/{id}?format=full", id)
                        .headers(h -> h.setBearerAuth(accessToken())).retrieve().body(Map.class);
                if (message != null) result.add(parser.parse(message));
            }
            return result;
        } catch (RestClientResponseException e) {
            LOG.warn("Gmail API rechazó la lectura de mensajes (HTTP {}).", e.getStatusCode().value());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Gmail API no pudo completar la consulta de mensajes.");
        } catch (ResourceAccessException e) {
            LOG.warn("No se pudo conectar con Gmail API durante la lectura ({}).", e.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "No fue posible conectar con Gmail API para leer mensajes.");
        }
    }

    public List<PendingMessage> readPending(int limit) {
        requireEnabled();
        try {
            String pendingLabelId = findLabelId(PENDING_LABEL);
            Map<?, ?> listing = http.get().uri(UriComponentsBuilder.fromUriString(API + "/messages")
                    .queryParam("labelIds", pendingLabelId).queryParam("maxResults", limit).build().encode().toUri())
                    .headers(h -> h.setBearerAuth(accessToken())).retrieve().body(Map.class);
            List<PendingMessage> result = new ArrayList<>();
            if (listing == null || !(listing.get("messages") instanceof List<?> messages)) return result;
            for (Object value : messages) {
                Map<?, ?> listedMessage = value instanceof Map<?, ?> map ? map : Map.of();
                String id = text(listedMessage.get("id"));
                if (id == null || id.isBlank()) continue;
                Map<?, ?> message = http.get().uri(API + "/messages/{id}?format=full", id)
                        .headers(h -> h.setBearerAuth(accessToken())).retrieve().body(Map.class);
                if (message == null || !(message.get("labelIds") instanceof List<?> labelIds)
                        || !labelIds.contains(pendingLabelId)) continue;
                GmailMessageParser.Message parsed = parser.parse(message);
                result.add(new PendingMessage(id, text(message.get("threadId")), parsed.sender(), parsed.originalSender(), parsed.subject(),
                        parsed.receivedAt(), parsed.sentAt(), parsed.body(), parsed.to(), parsed.cc(),
                        strings(message.get("labelIds")),parsed.rfcMessageId(),true));
            }
            return result;
        } catch (RestClientResponseException e) {
            LOG.warn("Gmail API rechazó la consulta de mensajes pendientes (HTTP {}).", e.getStatusCode().value());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Gmail API no pudo completar la consulta de mensajes pendientes.");
        } catch (ResourceAccessException e) {
            LOG.warn("No se pudo conectar con Gmail API durante la consulta de pendientes ({}).", e.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "No fue posible conectar con Gmail API para consultar mensajes pendientes.");
        }
    }

    /** Gmail history cursor used by the isolated support-ticket ingestion worker. */
    public String profileHistoryId() {
        requireEnabled();
        Map<?, ?> profile = http.get().uri(API + "/profile")
                .headers(h -> h.setBearerAuth(accessToken())).retrieve().body(Map.class);
        String id = profile == null ? null : text(profile.get("historyId"));
        if (id == null || id.isBlank()) throw unavailable("Gmail API no devolvió historyId.");
        return id;
    }

    public PendingPage listPendingPage(String pageToken, int pageSize) {
        requireEnabled();
        String label = findLabelId(PENDING_LABEL);
        var builder = UriComponentsBuilder.fromUriString(API + "/messages")
                .queryParam("labelIds", label).queryParam("maxResults", Math.min(100, Math.max(1, pageSize)));
        if (pageToken != null && !pageToken.isBlank()) builder.queryParam("pageToken", pageToken);
        Map<?, ?> listing;
        try { listing = http.get().uri(builder.build().encode().toUri())
                .headers(h -> h.setBearerAuth(accessToken())).retrieve().body(Map.class); }
        catch(RestClientResponseException e) { if(e.getStatusCode().value()==400&&pageToken!=null&&!pageToken.isBlank())throw new InvalidPageTokenException();throw e; }
        List<PendingMessage> messages = new ArrayList<>();
        if (listing != null && listing.get("messages") instanceof List<?> rows) {
            for (Object row : rows) {
                if (!(row instanceof Map<?, ?> item)) continue;
                String id = text(item.get("id"));
                PendingMessage eligible = id == null ? null : getEligibleMessage(id, label);
                if (eligible != null) messages.add(eligible);
            }
        }
        return new PendingPage(messages,text(listing == null ? null : listing.get("nextPageToken")));
    }

    public PendingMessage getEligibleMessage(String id) {
        requireEnabled();
        return getEligibleMessage(id, findLabelId(PENDING_LABEL));
    }

    /**
     * Reads only the approved Gmail message IDs and only metadata fields. This deliberately does not
     * call threads.get, labels.list, messages.modify, or any message-body endpoint.
     */
    public List<MessageMetadataResult> readDiagnosticMetadata(List<String> requestedIds) {
        List<String> messageIds = validateDiagnosticIds(requestedIds);
        requireEnabled();
        List<MessageMetadataResult> results = new ArrayList<>(messageIds.size());
        for (String messageId : messageIds) {
            try {
                var uri = UriComponentsBuilder.fromUriString(API + "/messages/{id}")
                        .queryParam("format", "metadata")
                        .queryParam("metadataHeaders", "From")
                        .queryParam("metadataHeaders", "To")
                        .queryParam("fields", "id,threadId,labelIds,internalDate,payload(headers(name,value))")
                        .buildAndExpand(messageId).encode().toUri();
                Map<?, ?> message = http.get().uri(uri)
                        .headers(headers -> headers.setBearerAuth(accessToken())).retrieve().body(Map.class);
                if (message == null || text(message.get("id")) == null) {
                    results.add(MessageMetadataResult.failure(messageId, "Gmail no devolvió metadatos para este mensaje."));
                    continue;
                }
                List<String> labelIds = strings(message.get("labelIds"));
                Map<?, ?> payload = message.get("payload") instanceof Map<?, ?> map ? map : Map.of();
                Map<String, String> headers = metadataHeaders(payload.get("headers"));
                CachedLabels labelCache = cachedLabels;
                List<String> supportLabels = supportLabels(labelIds, labelCache);
                boolean namesResolved = labelCache != null
                        && labelCache.expiresAt() > Instant.now().getEpochSecond()
                        && SUPPORT_LABELS.stream().allMatch(labelCache.ids()::containsKey);
                results.add(new MessageMetadataResult(messageId, true, text(message.get("id")),
                        text(message.get("threadId")), labelIds, number(message.get("internalDate")),
                        headers.get("from"), headers.get("to"),
                        DIAGNOSTIC_SYSTEM_LABELS.stream().filter(labelIds::contains).toList(), supportLabels,
                        namesResolved, null));
            } catch (RestClientResponseException ex) {
                results.add(MessageMetadataResult.failure(messageId, safeMetadataFailure(ex.getStatusCode().value())));
            } catch (ResourceAccessException ex) {
                results.add(MessageMetadataResult.failure(messageId, "No fue posible conectar con Gmail API."));
            } catch (Exception ex) {
                LOG.warn("Falló la lectura de metadatos de un mensaje Gmail ({})", ex.getClass().getSimpleName());
                results.add(MessageMetadataResult.failure(messageId, "No fue posible leer los metadatos del mensaje."));
            }
        }
        return results;
    }

    private static List<String> validateDiagnosticIds(List<String> requestedIds) {
        if (requestedIds == null || requestedIds.isEmpty() || requestedIds.size() > DIAGNOSTIC_MESSAGE_IDS.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Debe indicar entre 1 y " + DIAGNOSTIC_MESSAGE_IDS.size() + " IDs de la lista de diagnóstico.");
        }
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        for (String id : requestedIds) {
            if (id == null || !DIAGNOSTIC_MESSAGE_IDS.contains(id)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "La consulta solo admite IDs incluidos en la lista autorizada de diagnóstico.");
            }
            unique.add(id);
        }
        return List.copyOf(unique);
    }

    private static Map<String, String> metadataHeaders(Object rawHeaders) {
        java.util.LinkedHashMap<String, String> selected = new java.util.LinkedHashMap<>();
        if (rawHeaders instanceof List<?> headers) {
            for (Object value : headers) {
                if (!(value instanceof Map<?, ?> header)) continue;
                String name = text(header.get("name"));
                if (name == null || !(name.equalsIgnoreCase("From") || name.equalsIgnoreCase("To"))) continue;
                String key = name.toLowerCase(java.util.Locale.ROOT);
                if (!selected.containsKey(key)) selected.put(key, text(header.get("value")));
            }
        }
        return selected;
    }

    private static List<String> strings(Object value) {
        if (!(value instanceof List<?> list)) return List.of();
        return list.stream().map(SupportGmailService::text).filter(item -> item != null && !item.isBlank()).toList();
    }

    private static Long number(Object value) {
        if (value instanceof Number number) return number.longValue();
        if (value instanceof String string) try { return Long.parseLong(string); } catch (NumberFormatException ignored) { }
        return null;
    }

    private static List<String> supportLabels(List<String> labelIds, CachedLabels labels) {
        if (labels == null || labels.expiresAt() <= Instant.now().getEpochSecond()) return List.of();
        return SUPPORT_LABELS.stream().filter(name -> {
            String id = labels.ids().get(name);
            return id != null && labelIds.contains(id);
        }).toList();
    }

    private static String safeMetadataFailure(int status) {
        if (status == 404) return "Gmail no encontró este mensaje en la cuenta autorizada.";
        if (status == 401 || status == 403) return "Gmail rechazó la lectura; verifica la autorización vigente.";
        return "Gmail respondió con un error HTTP " + status + " al consultar este mensaje.";
    }

    public String lookupThreadId(String id) {
        requireEnabled();
        Map<?,?> message=http.get().uri(API+"/messages/{id}?format=metadata&metadataHeaders=From",id)
                .headers(h->h.setBearerAuth(accessToken())).retrieve().body(Map.class);
        String thread=message==null?null:text(message.get("threadId"));
        if(thread==null||thread.isBlank())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"No se pudo resolver el hilo del mensaje histórico.");
        return thread;
    }

    private PendingMessage getEligibleMessage(String id, String labelId) {
        try {
            Map<?, ?> message = http.get().uri(API + "/messages/{id}?format=full", id)
                    .headers(h -> h.setBearerAuth(accessToken())).retrieve().body(Map.class);
            if (message == null || !(message.get("labelIds") instanceof List<?> labels) || !labels.contains(labelId)) return null;
            GmailMessageParser.Message parsed = parser.parse(message);
            return new PendingMessage(id,text(message.get("threadId")),parsed.sender(),parsed.originalSender(),
                    parsed.subject(),parsed.receivedAt(),parsed.sentAt(),parsed.body(),parsed.to(),parsed.cc(),
                    strings(message.get("labelIds")),parsed.rfcMessageId(),true);
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 404) return null;
            throw e;
        }
    }

    public HistoryPage listHistoryPage(String startHistoryId, String pageToken, int pageSize) {
        requireEnabled();
        var builder = UriComponentsBuilder.fromUriString(API + "/history")
                .queryParam("startHistoryId", startHistoryId).queryParam("maxResults", Math.min(500, Math.max(1,pageSize)))
                .queryParam("historyTypes", "messageAdded").queryParam("historyTypes", "labelAdded");
        if (pageToken != null && !pageToken.isBlank()) builder.queryParam("pageToken", pageToken);
        Map<?, ?> response;
        try {
            response = http.get().uri(builder.build().encode().toUri())
                    .headers(h -> h.setBearerAuth(accessToken())).retrieve().body(Map.class);
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 404) throw new HistoryExpiredException();
            if (e.getStatusCode().value() == 400 && pageToken != null && !pageToken.isBlank()) throw new InvalidPageTokenException();
            throw e;
        }
        java.util.LinkedHashSet<String> ids = new java.util.LinkedHashSet<>();
        if (response != null && response.get("history") instanceof List<?> events) {
            for (Object eventValue : events) {
                if (!(eventValue instanceof Map<?, ?> event)) continue;
                addMessageIds(ids,event.get("messages"));
                addNestedMessageIds(ids,event.get("messagesAdded"));
                addNestedMessageIds(ids,event.get("labelsAdded"));
            }
        }
        return new HistoryPage(text(response == null ? null : response.get("historyId")),
                text(response == null ? null : response.get("nextPageToken")),List.copyOf(ids));
    }

    private static void addNestedMessageIds(java.util.Set<String> ids,Object values) {
        if(values instanceof List<?> rows) for(Object row:rows) if(row instanceof Map<?,?> map && map.get("message") != null) addMessageIds(ids,List.of(map.get("message")));
    }
    private static void addMessageIds(java.util.Set<String> ids,Object values) {
        if(values instanceof List<?> rows) for(Object row:rows) if(row instanceof Map<?,?> map) {
            String id=text(map.get("id"));if(id!=null&&!id.isBlank())ids.add(id);
        }
    }

    private String findLabelId(String labelName) {
        CachedLabels current=cachedLabels;
        if(current!=null&&current.expiresAt()>Instant.now().getEpochSecond()) {
            String found=current.ids().get(labelName);if(found!=null)return found;
            throw missingLabel(labelName);
        }
        Map<?, ?> response = http.get().uri(API + "/labels")
                .headers(h -> h.setBearerAuth(accessToken())).retrieve().body(Map.class);
        java.util.LinkedHashMap<String,String> found=new java.util.LinkedHashMap<>();
        if (response != null && response.get("labels") instanceof List<?> labels) {
            for (Object value : labels) {
                if (!(value instanceof Map<?, ?> label)) continue;
                String name=text(label.get("name")),id=text(label.get("id"));
                if(SUPPORT_LABELS.contains(name)&&id!=null&&!id.isBlank())found.put(name,id);
            }
        }
        cachedLabels=new CachedLabels(Map.copyOf(found),Instant.now().getEpochSecond()+300);
        String id=found.get(labelName);if(id==null)throw missingLabel(labelName);return id;
    }

    /** Resolves all support labels by exact name before starting a label synchronization batch. */
    public Map<String,String> supportLabelIds() {
        java.util.LinkedHashMap<String,String> result=new java.util.LinkedHashMap<>();
        for(String name:SUPPORT_LABELS)result.put(name,findLabelId(name));
        return Map.copyOf(result);
    }

    /** Applies the desired support label to one message while preserving every unrelated Gmail label. */
    public void synchronizeMessageLabels(String gmailMessageId,String desired) {
        synchronizeLabels(API+"/messages/{id}/modify",gmailMessageId,desired,false);
    }

    /** Applies a support label state to every existing message in the Gmail conversation. */
    public void synchronizeThreadLabels(String gmailThreadId,String desired) {
        if(blank(gmailThreadId))throw new IllegalArgumentException("El hilo Gmail es obligatorio para sincronizar etiquetas por conversación.");
        synchronizeLabels(API+"/threads/{id}/modify",gmailThreadId,desired,true);
    }

    private void synchronizeLabels(String endpoint,String id,String desired,boolean thread) {
        requireEnabled();
        Map<String,String> ids=supportLabelIds();
        String desiredName=switch(desired) {
            case "PROCESADO" -> "MesaSoporte/Procesado";
            case "RESUELTO" -> "MesaSoporte/Resuelto";
            case "DESCARTADO" -> "MesaSoporte/Descartado";
            case "SIN_ETIQUETA_SOPORTE" -> null;
            default -> throw new IllegalArgumentException("Estado de etiqueta de soporte no reconocido.");
        };
        List<String> add=desiredName==null?List.of():List.of(ids.get(desiredName));
        List<String> remove=SUPPORT_LABELS.stream().filter(name->!name.equals(desiredName)).map(ids::get).toList();
        Map<String,Object> payload=Map.of("addLabelIds",add,"removeLabelIds",remove);
        try {
            http.post().uri(endpoint,id).headers(h->h.setBearerAuth(accessToken()))
                    .contentType(MediaType.APPLICATION_JSON).body(payload).retrieve().toBodilessEntity();
        } catch(RestClientResponseException ex) {
            if(ex.getStatusCode().value()==404) {
                if(thread)throw new GmailThreadNotFoundException();
                throw new GmailMessageNotFoundException();
            }
            throw ex;
        }
    }

    private static ResponseStatusException missingLabel(String name) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND,"No existe la etiqueta Gmail requerida: "+name+". Créala manualmente; no se modificó ningún mensaje.");
    }

    private boolean grantedScope(Map<?,?> tokenResponse,String accessToken,String required) {
        String scope=tokenResponse==null?null:text(tokenResponse.get("scope"));
        if(scope==null||scope.isBlank()) {
            Map<?,?> info=http.get().uri(UriComponentsBuilder.fromUriString(TOKEN_INFO_URL)
                    .queryParam("access_token",accessToken).build().encode().toUri())
                    .retrieve().body(Map.class);
            scope=info==null?null:text(info.get("scope"));
        }
        if(scope==null)return false;
        return java.util.Arrays.asList(scope.trim().split("\\s+")).contains(required);
    }

    public String send(String recipient, String subject, String body) {
        requireEnabled();
        try {
            Session session = Session.getInstance(new Properties());
            MimeMessage mime = new MimeMessage(session);
            mime.setFrom(new InternetAddress(properties.mailbox(), SUPPORT_SENDER_DISPLAY_NAME, StandardCharsets.UTF_8.name()));
            mime.setRecipient(RecipientType.TO, new InternetAddress(recipient, true));
            mime.setSubject(subject, StandardCharsets.UTF_8.name());
            mime.setText(body, StandardCharsets.UTF_8.name());
            mime.saveChanges();
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(); mime.writeTo(bytes);
            String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
            Map<?, ?> response = http.post().uri(API + "/messages/send").headers(h -> h.setBearerAuth(accessToken()))
                    .contentType(MediaType.APPLICATION_JSON).body(Map.of("raw", raw)).retrieve().body(Map.class);
            return response == null ? "" : text(response.get("id"));
        } catch (ResponseStatusException e) { throw e; }
        catch (Exception e) {
            LOG.warn("No se pudo enviar correo de prueba Gmail ({}).", e.getClass().getSimpleName());
            throw unavailable("No fue posible enviar el correo de prueba mediante Gmail API.");
        }
    }

    /** Sends a support notification with a stable RFC Message-ID. When a Gmail thread is supplied,
     * the message is attached to it and references its first RFC message. */
    public String sendNotification(String recipient, String cc, String subject, String body,
            String threadId, String stableMessageId) {
        return sendNotificationResult(recipient,cc,subject,body,threadId,stableMessageId).gmailMessageId();
    }

    public GmailSendResult sendNotificationResult(String recipient,String cc,String subject,String body,
            String threadId,String stableMessageId) {
        requireEnabled();
        try {
            Session session=Session.getInstance(new Properties());MimeMessage mime=new MimeMessage(session);
            mime.setFrom(new InternetAddress(properties.mailbox(),SUPPORT_SENDER_DISPLAY_NAME,StandardCharsets.UTF_8.name()));
            mime.setRecipient(RecipientType.TO,new InternetAddress(recipient,true));
            if(cc!=null&&!cc.isBlank())for(String address:cc.split(","))if(!address.isBlank())mime.addRecipient(RecipientType.CC,new InternetAddress(address.trim(),true));
            String threadSubject=subject;
            if(stableMessageId!=null&&!stableMessageId.isBlank())mime.setHeader("Message-ID",stableMessageId);
            mime.setHeader("X-GORE-DTI-Support-Notification","true");
            if(threadId!=null&&!threadId.isBlank()) {
                ThreadReplyContext context=threadReplyContext(threadId);
                if(context==null||context.messageId()==null||context.subject()==null)throw unavailable("No se encontró la referencia RFC y el asunto del hilo original; se reintentará sin crear un hilo nuevo.");
                threadSubject=context.subject();mime.setHeader("In-Reply-To",context.messageId());mime.setHeader("References",context.messageId());
            }
            mime.setSubject(threadSubject,StandardCharsets.UTF_8.name());mime.setText(body,StandardCharsets.UTF_8.name());
            mime.saveChanges();if(stableMessageId!=null&&!stableMessageId.isBlank())mime.setHeader("Message-ID",stableMessageId);
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();mime.writeTo(bytes);
            String raw=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
            Map<String,Object> payload=new java.util.LinkedHashMap<>();payload.put("raw",raw);
            if(threadId!=null&&!threadId.isBlank())payload.put("threadId",threadId);
            Map<?,?> response=http.post().uri(API+"/messages/send").headers(h->h.setBearerAuth(accessToken()))
                    .contentType(MediaType.APPLICATION_JSON).body(payload).retrieve().body(Map.class);
            String gmailMessageId=text(response==null?null:response.get("id"));
            String gmailThreadId=text(response==null?null:response.get("threadId"));
            if(gmailMessageId==null||gmailMessageId.isBlank()||gmailThreadId==null||gmailThreadId.isBlank())
                throw unavailable("Gmail aceptó o pudo aceptar el envío, pero no devolvió los identificadores necesarios; se requiere conciliación por Message-ID.");
            return new GmailSendResult(gmailMessageId,gmailThreadId);
        } catch(ResponseStatusException e){throw e;}
        catch(Exception e){LOG.warn("No se pudo despachar una notificación de soporte Gmail ({}).",e.getClass().getSimpleName());throw unavailable("No fue posible enviar la notificación mediante Gmail API.");}
    }

    /** Checks Gmail Sent before retrying an outbox item whose previous HTTP result was uncertain. */
    public boolean notificationAlreadySent(String stableMessageId) {
        return lookupSentNotification(stableMessageId).status()==SentLookupStatus.FOUND;
    }

    public SentNotificationLookup lookupSentNotification(String stableMessageId) {
        requireEnabled();if(stableMessageId==null||stableMessageId.isBlank())return new SentNotificationLookup(SentLookupStatus.NOT_FOUND,null,null);
        try {
            String query="in:sent rfc822msgid:"+stableMessageId.replace("<","").replace(">","");
            Map<?,?> response=http.get().uri(UriComponentsBuilder.fromUriString(API+"/messages")
                    .queryParam("q",query).queryParam("maxResults",1).build().encode().toUri())
                    .headers(h->h.setBearerAuth(accessToken())).retrieve().body(Map.class);
            if(response==null||!(response.get("messages") instanceof List<?> rows)||rows.isEmpty())return new SentNotificationLookup(SentLookupStatus.NOT_FOUND,null,null);
            Object row=rows.getFirst();String id=row instanceof Map<?,?> map?text(map.get("id")):null;
            if(id==null||id.isBlank())return new SentNotificationLookup(SentLookupStatus.UNKNOWN,null,null);
            Map<?,?> sent=http.get().uri(API+"/messages/{id}?format=metadata&metadataHeaders=Message-ID",id)
                    .headers(h->h.setBearerAuth(accessToken())).retrieve().body(Map.class);
            String threadId=text(sent==null?null:sent.get("threadId"));
            if(threadId==null||threadId.isBlank())return new SentNotificationLookup(SentLookupStatus.UNKNOWN,id,null);
            return new SentNotificationLookup(SentLookupStatus.FOUND,id,threadId);
        } catch(Exception e){LOG.warn("No se pudo verificar el estado de una notificación Gmail ({}).",e.getClass().getSimpleName());return new SentNotificationLookup(SentLookupStatus.UNKNOWN,null,null);}
    }

    public String mailbox(){return properties.mailbox();}

    private ThreadReplyContext threadReplyContext(String threadId) {
        Map<?,?> thread=http.get().uri(UriComponentsBuilder.fromUriString(API+"/threads/{id}")
                .queryParam("format","metadata").queryParam("metadataHeaders","Message-ID").queryParam("metadataHeaders","Subject").buildAndExpand(threadId).encode().toUri())
                .headers(h->h.setBearerAuth(accessToken())).retrieve().body(Map.class);
        if(thread==null||!(thread.get("messages") instanceof List<?> messages))return null;
        ThreadReplyContext last=null;
        for(Object value:messages)if(value instanceof Map<?,?> message&&message.get("payload") instanceof Map<?,?> payload
                &&payload.get("headers") instanceof List<?> headers){String id=null,subject=null;
            for(Object item:headers)if(item instanceof Map<?,?> header){if("message-id".equalsIgnoreCase(text(header.get("name"))))id=text(header.get("value"));if("subject".equalsIgnoreCase(text(header.get("name"))))subject=text(header.get("value"));}
            if(id!=null&&!id.isBlank())last=new ThreadReplyContext(id,subject);
        }
        return last;
    }

    public boolean connected() { return repository.find().isPresent(); }

    private String mailboxProfile(String access) {
        Map<?, ?> profile = http.get().uri(API + "/profile").headers(h -> h.setBearerAuth(access))
                .retrieve().body(Map.class);
        String address = profile == null ? null : text(profile.get("emailAddress"));
        if (address == null || address.isBlank()) throw unavailable("Gmail API no devolvió la cuenta autorizada.");
        return address;
    }

    private String accessToken() {
        requireEnabled(); requireConfiguration();
        CachedAccess current = cachedAccess;
        if (current != null && current.expiresAt() > Instant.now().getEpochSecond() + 60) return current.value();
        SupportGmailRepository.Credential credential = repository.find().orElseThrow(
                () -> unavailable("La cuenta Gmail de Soporte todavía no está autorizada."));
        if (!credential.mailbox().equalsIgnoreCase(properties.mailbox())) throw unavailable(
                "La cuenta persistida no coincide con SUPPORT_GMAIL_MAILBOX.");
        Map<?, ?> tokens;
        try {
            tokens = http.post().uri(TOKEN_URL).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form(Map.of("client_id", properties.clientId(), "client_secret", properties.clientSecret(),
                            "refresh_token", cipher.decrypt(credential.encryptedRefreshToken()), "grant_type", "refresh_token")))
                    .retrieve().body(Map.class);
        } catch (RestClientResponseException e) {
            LOG.warn("Google OAuth rechazó la renovación Gmail de Soporte (HTTP {}).", e.getStatusCode().value());
            throw unavailable("No fue posible renovar el acceso Gmail; vuelve a autorizar la cuenta.");
        }
        String token = tokens == null ? null : text(tokens.get("access_token"));
        if (token == null || token.isBlank()) throw unavailable("Google OAuth no renovó el acceso Gmail.");
        CachedAccess fresh = new CachedAccess(token, expiry(tokens));
        cachedAccess = fresh;
        return fresh.value();
    }

    private static long expiry(Map<?, ?> tokens) {
        long lifetime = tokens.get("expires_in") instanceof Number n ? Math.max(0, n.longValue()) : 3600;
        return Instant.now().getEpochSecond() + lifetime;
    }

    private void consumeState(String state) {
        Long expires = state == null ? null : states.remove(state);
        if (expires == null || expires < System.currentTimeMillis())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El estado OAuth es inválido o venció.");
    }
    private void requireEnabled() {
        if (!properties.enabled()) throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                "La integración Gmail de Soporte está deshabilitada.");
    }
    private void requireConfiguration() {
        if (blank(properties.clientId()) || blank(properties.clientSecret()) || blank(properties.mailbox())
                || blank(properties.encryptionKey())) throw unavailable("Falta configuración OAuth Gmail de Soporte.");
    }
    private static LinkedMultiValueMap<String, String> form(Map<String, String> values) {
        LinkedMultiValueMap<String, String> form = new LinkedMultiValueMap<>(); values.forEach(form::add); return form;
    }
    private static String text(Object value) { return value == null ? null : value.toString(); }
    private static boolean blank(String value) { return value == null || value.isBlank(); }
    private static ResponseStatusException unavailable(String message) {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, message);
    }
    private record CachedAccess(String value, long expiresAt) {}
    private record CachedLabels(Map<String,String> ids,long expiresAt) {}
    private record ThreadReplyContext(String messageId,String subject) {}
    public enum SentLookupStatus { FOUND, NOT_FOUND, UNKNOWN }
    public record GmailSendResult(String gmailMessageId,String gmailThreadId) {}
    public record SentNotificationLookup(SentLookupStatus status,String gmailMessageId,String gmailThreadId) {}
    public static final class GmailMessageNotFoundException extends RuntimeException {
        private static final long serialVersionUID=1L;
        public GmailMessageNotFoundException(){super("El mensaje Gmail no existe o ya no es accesible.");}
    }
    public static final class GmailThreadNotFoundException extends RuntimeException {
        private static final long serialVersionUID=1L;
        public GmailThreadNotFoundException(){super("El hilo Gmail no existe o ya no es accesible.");}
    }
    public record PendingMessage(String gmailMessageId, String threadId, String sender, String originalSender, String subject,
            Instant receivedAt, Instant sentAt, String body, String to, String cc, List<String> labelIds,
            String rfcMessageId, boolean pendingLabel) {
        public PendingMessage(String gmailMessageId,String threadId,String sender,String originalSender,String subject,
                Instant receivedAt,Instant sentAt,String body,String to,String cc,boolean pendingLabel) {
            this(gmailMessageId,threadId,sender,originalSender,subject,receivedAt,sentAt,body,to,cc,List.of(),null,pendingLabel);
        }
        public PendingMessage(String gmailMessageId, String threadId, String sender, String originalSender, String subject,
                Instant receivedAt, String body, String to, String cc, boolean pendingLabel) {
            this(gmailMessageId,threadId,sender,originalSender,subject,receivedAt,null,body,to,cc,List.of(),null,pendingLabel);
        }
        public PendingMessage(String gmailMessageId,String sender,String originalSender,String subject,Instant receivedAt,String body) {
            this(gmailMessageId,null,sender,originalSender,subject,receivedAt,null,body,"","",List.of(),null,true);
        }
    }

    public record MessageMetadataResult(String requestedId, boolean success, String id, String threadId,
            List<String> labelIds, Long internalDate, String from, String to, List<String> systemLabels,
            List<String> supportLabels, boolean supportLabelNamesResolved, String error) {
        static MessageMetadataResult failure(String requestedId, String error) {
            return new MessageMetadataResult(requestedId, false, null, null, List.of(), null,
                    null, null, List.of(), List.of(), false, error);
        }
    }
    public record PendingPage(List<PendingMessage> messages,String nextPageToken) {}
    public record HistoryPage(String historyId,String nextPageToken,List<String> messageIds) {}
    public static final class HistoryExpiredException extends RuntimeException {}
    public static final class InvalidPageTokenException extends RuntimeException {}
}
