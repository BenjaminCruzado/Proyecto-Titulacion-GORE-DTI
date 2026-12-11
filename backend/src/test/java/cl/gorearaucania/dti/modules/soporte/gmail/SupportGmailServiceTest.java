package cl.gorearaucania.dti.modules.soporte.gmail;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import org.springframework.http.MediaType;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Properties;
import com.fasterxml.jackson.databind.ObjectMapper;

class SupportGmailServiceTest {
    @Test void springCanCreateServiceUsingItsInjectedConstructor() {
        SupportGmailProperties properties = properties();
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.registerBean(SupportGmailProperties.class, () -> properties);
            context.registerBean(SupportGmailRepository.class, () -> mock(SupportGmailRepository.class));
            context.registerBean(SupportGmailTokenCipher.class, () -> new SupportGmailTokenCipher(properties));
            context.register(SupportGmailService.class);
            context.refresh();
            org.junit.jupiter.api.Assertions.assertNotNull(context.getBean(SupportGmailService.class));
        }
    }

    @Test void requestsReadOnlySendAndModifyScopesForConfiguredMailbox() {
        SupportGmailProperties properties = new SupportGmailProperties(true, "oauth-client", "oauth-secret",
                "http://localhost:8080/api/support/gmail/callback", "practicante@gorearaucania.cl",
                Base64.getEncoder().encodeToString(new byte[32]));
        SupportGmailService service = new SupportGmailService(properties, mock(SupportGmailRepository.class),
                new SupportGmailTokenCipher(properties));
        String url = service.authorizationUrl();
        assertTrue(url.contains("gmail.readonly"));
        assertTrue(url.contains("gmail.send"));
        assertTrue(url.contains("access_type=offline"));
        assertEquals("http://localhost:8080/api/support/gmail/callback",
                org.springframework.web.util.UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst("redirect_uri"));
        org.junit.jupiter.api.Assertions.assertTrue(url.contains("gmail.modify"));
    }

    @Test void sendsMimeWithSupportDisplayNameAndConfiguredMailbox() {
        SupportGmailProperties properties = properties();
        SupportGmailTokenCipher cipher = new SupportGmailTokenCipher(properties);
        SupportGmailRepository repository = repositoryWithToken(properties, cipher);
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SupportGmailService service = new SupportGmailService(properties, repository, cipher, builder.build());
        expectRefresh(server);
        server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/messages/send"))
                .andExpect(method(HttpMethod.POST)).andExpect(header("Authorization", "Bearer refreshed"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(request -> {
                    try {
                        byte[] requestBytes = ((ByteArrayOutputStream) request.getBody()).toByteArray();
                        String raw = new ObjectMapper().readTree(requestBytes).get("raw").asText();
                        byte[] mimeBytes = Base64.getUrlDecoder().decode(raw);
                        MimeMessage mime = new MimeMessage(Session.getInstance(new Properties()),
                                new ByteArrayInputStream(mimeBytes));
                        InternetAddress from = (InternetAddress) mime.getFrom()[0];
                        InternetAddress to = (InternetAddress) mime.getRecipients(jakarta.mail.Message.RecipientType.TO)[0];
                        assertEquals("PRUEBA Mesa de Soporte", from.getPersonal());
                        assertEquals(properties.mailbox(), from.getAddress());
                        assertEquals("prueba@example.org", to.getAddress());
                        assertEquals("Prueba de Mesa", mime.getSubject());
                        assertEquals("Mensaje de prueba", mime.getContent());
                    } catch (Exception e) {
                        throw new AssertionError("No se pudo validar el MIME enviado", e);
                    }
                })
                .andRespond(withSuccess("{\"id\":\"sent-test-message\"}", MediaType.APPLICATION_JSON));

        assertEquals("sent-test-message", service.send("prueba@example.org", "Prueba de Mesa", "Mensaje de prueba"));
        server.verify();
    }

    @Test void sendsSupportNotificationInOriginalGmailThreadWithStableMessageId(){
        SupportGmailProperties properties=properties();SupportGmailTokenCipher cipher=new SupportGmailTokenCipher(properties);
        RestClient.Builder builder=RestClient.builder();MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        SupportGmailService service=new SupportGmailService(properties,repositoryWithToken(properties,cipher),cipher,builder.build());expectRefresh(server);
        server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/threads/thread-1?format=metadata&metadataHeaders=Message-ID&metadataHeaders=Subject"))
                .andExpect(method(HttpMethod.GET)).andRespond(withSuccess("{\"messages\":[{\"payload\":{\"headers\":[{\"name\":\"Message-ID\",\"value\":\"<original@example.org>\"},{\"name\":\"Subject\",\"value\":\"Ayuda original\"}]}}]}",MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/messages/send")).andExpect(method(HttpMethod.POST))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)).andExpect(request->{
                    try{var json=new ObjectMapper().readTree(((ByteArrayOutputStream)request.getBody()).toByteArray());assertEquals("thread-1",json.get("threadId").asText());
                        MimeMessage mime=new MimeMessage(Session.getInstance(new Properties()),new ByteArrayInputStream(Base64.getUrlDecoder().decode(json.get("raw").asText())));
                        InternetAddress from=(InternetAddress)mime.getFrom()[0];
                        assertEquals("PRUEBA Mesa de Soporte",from.getPersonal());assertEquals(properties.mailbox(),from.getAddress());
                        assertEquals("<stable-notification@gorearaucania.cl>",mime.getHeader("Message-ID",null));assertEquals("<original@example.org>",mime.getHeader("In-Reply-To",null));
                        assertEquals("practicante@gorearaucania.cl",((InternetAddress)mime.getRecipients(jakarta.mail.Message.RecipientType.TO)[0]).getAddress());
                        assertEquals("support@gorearaucania.cl",((InternetAddress)mime.getRecipients(jakarta.mail.Message.RecipientType.CC)[0]).getAddress());assertEquals("Ayuda original",mime.getSubject());
                    }catch(Exception ex){throw new AssertionError("No se pudo validar la respuesta MIME en el hilo",ex);}
                }).andRespond(withSuccess("{\"id\":\"sent-notification\",\"threadId\":\"thread-1\"}",MediaType.APPLICATION_JSON));
        assertEquals("sent-notification",service.sendNotification("practicante@gorearaucania.cl","support@gorearaucania.cl","Aviso RF-SOP-02","Cuerpo","thread-1","<stable-notification@gorearaucania.cl>"));server.verify();
    }

    @Test void usesInitialTokenExpiresInAndKeepsSixtySecondSafetyMargin() {
        SupportGmailProperties properties = properties();
        SupportGmailTokenCipher cipher = new SupportGmailTokenCipher(properties);
        SupportGmailRepository repository = mock(SupportGmailRepository.class);
        when(repository.find()).thenReturn(Optional.of(new SupportGmailRepository.Credential(
                properties.mailbox(), cipher.encrypt("refresh-token"))));
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SupportGmailService service = new SupportGmailService(properties, repository, cipher, builder.build());
        String state = UriComponentsBuilder.fromUriString(service.authorizationUrl()).build()
                .getQueryParams().getFirst("state");

        server.expect(requestTo("https://oauth2.googleapis.com/token")).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"access_token\":\"initial\",\"refresh_token\":\"refresh-token\",\"expires_in\":30,\"scope\":\"https://www.googleapis.com/auth/gmail.readonly https://www.googleapis.com/auth/gmail.send https://www.googleapis.com/auth/gmail.modify\"}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/profile"))
                .andExpect(method(HttpMethod.GET)).andExpect(header("Authorization", "Bearer initial"))
                .andRespond(withSuccess("{\"emailAddress\":\"" + properties.mailbox() + "\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://oauth2.googleapis.com/token")).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"access_token\":\"renewed\",\"expires_in\":3600}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/messages?labelIds=INBOX&maxResults=1"))
                .andExpect(method(HttpMethod.GET)).andExpect(header("Authorization", "Bearer renewed"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        service.acceptAuthorization("authorization-code", state);
        assertEquals(0, service.readRecent(1).size());
        server.verify();
        verify(repository).save(org.mockito.ArgumentMatchers.eq(properties.mailbox()), org.mockito.ArgumentMatchers.any());
    }

    @Test void doesNotReplaceCredentialWhenExpandedScopeWasNotGranted() {
        SupportGmailProperties properties=properties();SupportGmailTokenCipher cipher=new SupportGmailTokenCipher(properties);
        SupportGmailRepository repository=repositoryWithToken(properties,cipher);RestClient.Builder builder=RestClient.builder();
        MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();SupportGmailService service=new SupportGmailService(properties,repository,cipher,builder.build());
        String state=UriComponentsBuilder.fromUriString(service.authorizationUrl()).build().getQueryParams().getFirst("state");
        server.expect(requestTo("https://oauth2.googleapis.com/token")).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"access_token\":\"narrow\",\"refresh_token\":\"new-refresh\",\"scope\":\"https://www.googleapis.com/auth/gmail.readonly https://www.googleapis.com/auth/gmail.send\"}",MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/profile")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"emailAddress\":\""+properties.mailbox()+"\"}",MediaType.APPLICATION_JSON));
        ResponseStatusException error=assertThrows(ResponseStatusException.class,()->service.acceptAuthorization("code",state));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE,error.getStatusCode());
        verify(repository,org.mockito.Mockito.never()).save(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.any());
        server.verify();
    }

    @Test void doesNotReplaceCredentialWhenGoogleAuthorizedAnotherMailbox() {
        SupportGmailProperties properties=properties();SupportGmailTokenCipher cipher=new SupportGmailTokenCipher(properties);
        SupportGmailRepository repository=repositoryWithToken(properties,cipher);RestClient.Builder builder=RestClient.builder();
        MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();SupportGmailService service=new SupportGmailService(properties,repository,cipher,builder.build());
        String state=UriComponentsBuilder.fromUriString(service.authorizationUrl()).build().getQueryParams().getFirst("state");
        server.expect(requestTo("https://oauth2.googleapis.com/token")).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"access_token\":\"wrong-account\",\"refresh_token\":\"new-refresh\",\"scope\":\"https://www.googleapis.com/auth/gmail.readonly https://www.googleapis.com/auth/gmail.send https://www.googleapis.com/auth/gmail.modify\"}",MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/profile")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"emailAddress\":\"different@example.org\"}",MediaType.APPLICATION_JSON));
        ResponseStatusException error=assertThrows(ResponseStatusException.class,()->service.acceptAuthorization("code",state));
        assertEquals(HttpStatus.FORBIDDEN,error.getStatusCode());verify(repository,org.mockito.Mockito.never()).save(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.any());server.verify();
    }

    @Test void returnsControlledBadGatewayWhenGmailRejectsMessageListing() {
        SupportGmailProperties properties = properties();
        SupportGmailTokenCipher cipher = new SupportGmailTokenCipher(properties);
        SupportGmailRepository repository = repositoryWithToken(properties, cipher);
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SupportGmailService service = new SupportGmailService(properties, repository, cipher, builder.build());
        expectRefresh(server);
        server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/messages?labelIds=INBOX&maxResults=1"))
                .andExpect(method(HttpMethod.GET)).andRespond(withStatus(HttpStatus.FORBIDDEN));

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.readRecent(1));
        assertEquals(HttpStatus.BAD_GATEWAY, error.getStatusCode());
        assertEquals("Gmail API no pudo completar la consulta de mensajes.", error.getReason());
        server.verify();
    }

    @Test void returnsControlledBadGatewayWhenGmailRejectsFetchingMessage() {
        SupportGmailProperties properties = properties();
        SupportGmailTokenCipher cipher = new SupportGmailTokenCipher(properties);
        SupportGmailRepository repository = repositoryWithToken(properties, cipher);
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SupportGmailService service = new SupportGmailService(properties, repository, cipher, builder.build());
        expectRefresh(server);
        server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/messages?labelIds=INBOX&maxResults=1"))
                .andExpect(method(HttpMethod.GET)).andRespond(withSuccess("{\"messages\":[{\"id\":\"msg-1\"}]}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/messages/msg-1?format=full"))
                .andExpect(method(HttpMethod.GET)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.readRecent(1));
        assertEquals(HttpStatus.BAD_GATEWAY, error.getStatusCode());
        assertEquals("Gmail API no pudo completar la consulta de mensajes.", error.getReason());
        server.verify();
    }

    @Test void readsOnlyMessagesWithPendingLabelAndPreservesGmailId() {
        SupportGmailProperties properties = properties();
        SupportGmailTokenCipher cipher = new SupportGmailTokenCipher(properties);
        SupportGmailRepository repository = repositoryWithToken(properties, cipher);
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SupportGmailService service = new SupportGmailService(properties, repository, cipher, builder.build());
        expectRefresh(server);
        server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/labels"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"labels\":[{\"id\":\"Label_pending\",\"name\":\"MesaSoporte/Pendiente\"},"
                        + "{\"id\":\"Label_processed\",\"name\":\"MesaSoporte/Procesado\"},"
                        + "{\"id\":\"Label_discarded\",\"name\":\"MesaSoporte/Descartado\"}]}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/messages?labelIds=Label_pending&maxResults=5"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"messages\":[{\"id\":\"gmail-pending-123\"},{\"id\":\"gmail-processed-456\"},"
                        + "{\"id\":\"gmail-discarded-789\"}]}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/messages/gmail-pending-123?format=full"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"id\":\"gmail-pending-123\",\"labelIds\":[\"Label_pending\",\"SENT\"],"
                        + "\"internalDate\":\"1700000000000\",\"payload\":{\"headers\":["
                        + "{\"name\":\"From\",\"value\":\"solicitante@example.org\"},"
                        + "{\"name\":\"Subject\",\"value\":\"Ayuda\"},"
                        + "{\"name\":\"Message-ID\",\"value\":\"<original-sent@gorearaucania.cl>\"}],\"mimeType\":\"text/plain\","
                        + "\"body\":{\"data\":\"SG9sYQ\"}}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/messages/gmail-processed-456?format=full"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"id\":\"gmail-processed-456\",\"labelIds\":[\"Label_processed\"],"
                        + "\"payload\":{\"headers\":[],\"mimeType\":\"text/plain\",\"body\":{\"data\":\"Tm8\"}}}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/messages/gmail-discarded-789?format=full"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"id\":\"gmail-discarded-789\",\"labelIds\":[\"Label_discarded\"],"
                        + "\"payload\":{\"headers\":[],\"mimeType\":\"text/plain\",\"body\":{\"data\":\"Tm8\"}}}",
                        MediaType.APPLICATION_JSON));

        List<SupportGmailService.PendingMessage> messages = service.readPending(5);

        assertEquals(1, messages.size());
        SupportGmailService.PendingMessage pending = messages.getFirst();
        assertEquals("gmail-pending-123", pending.gmailMessageId());
        assertEquals("solicitante@example.org", pending.sender());
        assertEquals("Ayuda", pending.subject());
        assertEquals(List.of("Label_pending","SENT"),pending.labelIds());
        assertEquals("<original-sent@gorearaucania.cl>",pending.rfcMessageId());
        assertEquals(1_700_000_000L, pending.receivedAt().getEpochSecond());
        assertEquals("Hola", pending.body());
        server.verify();
    }

    @Test void readsOnlyAllowlistedMessageMetadataWithoutBodyOrLabelMutation() throws Exception {
        SupportGmailProperties properties=properties();SupportGmailTokenCipher cipher=new SupportGmailTokenCipher(properties);
        RestClient.Builder builder=RestClient.builder();MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        SupportGmailService service=new SupportGmailService(properties,repositoryWithToken(properties,cipher),cipher,builder.build());expectRefresh(server);
        String id="1a26174610a47143";
        server.expect(request -> assertMetadataRequest(request,id))
                .andExpect(header("Authorization","Bearer refreshed"))
                .andRespond(withSuccess("{\"id\":\""+id+"\",\"threadId\":\"thread-1\",\"labelIds\":[\"INBOX\",\"SENT\",\"SPAM\",\"Label_101\"],"
                        +"\"internalDate\":\"1765380000000\",\"snippet\":\"MUST_NOT_RETURN\",\"payload\":{\"mimeType\":\"text/plain\","
                        +"\"headers\":[{\"name\":\"From\",\"value\":\"origin@example.org\"},{\"name\":\"To\",\"value\":\"support@example.org\"}],"
                        +"\"body\":{\"data\":\"MUST_NOT_READ\"}}}",MediaType.APPLICATION_JSON));

        var result=service.readDiagnosticMetadata(List.of(id)).getFirst();
        assertTrue(result.success());assertEquals(id,result.id());assertEquals("thread-1",result.threadId());
        assertEquals(List.of("INBOX","SENT","SPAM","Label_101"),result.labelIds());
        assertEquals(1_765_380_000_000L,result.internalDate());assertEquals("origin@example.org",result.from());
        assertEquals("support@example.org",result.to());assertEquals(List.of("SENT","INBOX","SPAM"),result.systemLabels());
        String json=new ObjectMapper().writeValueAsString(result);
        assertFalse(json.contains("MUST_NOT_READ"));assertFalse(json.contains("MUST_NOT_RETURN"));
        assertFalse(json.contains("access_token"));assertFalse(json.contains("refresh_token"));
        server.verify();
    }

    @Test void reportsPerMessageFailureAndContinuesWithFollowingIds() {
        SupportGmailProperties properties=properties();SupportGmailTokenCipher cipher=new SupportGmailTokenCipher(properties);
        RestClient.Builder builder=RestClient.builder();MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        SupportGmailService service=new SupportGmailService(properties,repositoryWithToken(properties,cipher),cipher,builder.build());expectRefresh(server);
        String missing="1a2617b64dd5541e", present="1a2614ec12a9913c";
        server.expect(request -> assertMetadataRequest(request,missing)).andRespond(withStatus(HttpStatus.NOT_FOUND)
                .body("{\"error\":\"PRIVATE_RESPONSE_BODY\"}").contentType(MediaType.APPLICATION_JSON));
        server.expect(request -> assertMetadataRequest(request,present)).andRespond(withSuccess(
                "{\"id\":\""+present+"\",\"threadId\":\"thread-2\",\"labelIds\":[\"INBOX\"],\"internalDate\":123,"
                        +"\"payload\":{\"headers\":[{\"name\":\"From\",\"value\":\"a@example.org\"},{\"name\":\"To\",\"value\":\"b@example.org\"}]}}",
                MediaType.APPLICATION_JSON));

        var results=service.readDiagnosticMetadata(List.of(missing,present));
        assertEquals(2,results.size());assertFalse(results.get(0).success());
        assertEquals("Gmail no encontró este mensaje en la cuenta autorizada.",results.get(0).error());
        assertTrue(results.get(1).success());assertEquals(present,results.get(1).id());server.verify();
    }

    @Test void rejectsIdsOutsideTheApprovedDiagnosticListBeforeCallingGmail() {
        SupportGmailProperties properties=properties();SupportGmailTokenCipher cipher=new SupportGmailTokenCipher(properties);
        RestClient.Builder builder=RestClient.builder();MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        SupportGmailService service=new SupportGmailService(properties,repositoryWithToken(properties,cipher),cipher,builder.build());
        ResponseStatusException error=assertThrows(ResponseStatusException.class,
                ()->service.readDiagnosticMetadata(List.of("not-approved")));
        assertEquals(HttpStatus.BAD_REQUEST,error.getStatusCode());server.verify();
    }

    private static void assertMetadataRequest(org.springframework.http.client.ClientHttpRequest request,String id) throws java.io.IOException {
        assertEquals(HttpMethod.GET,request.getMethod());
        java.net.URI uri=request.getURI();
        assertTrue(uri.getPath().endsWith("/messages/"+id));
        String query=java.net.URLDecoder.decode(uri.getRawQuery(),java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(query.contains("format=metadata"));
        assertTrue(query.contains("metadataHeaders=From"));
        assertTrue(query.contains("metadataHeaders=To"));
        assertTrue(query.contains("fields=id,threadId,labelIds,internalDate,payload(headers(name,value))"));
        assertFalse(query.contains("body"));assertFalse(query.contains("snippet"));
    }

    @Test void returnsClearNotFoundWhenPendingLabelDoesNotExist() {
        SupportGmailProperties properties = properties();
        SupportGmailTokenCipher cipher = new SupportGmailTokenCipher(properties);
        SupportGmailRepository repository = repositoryWithToken(properties, cipher);
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SupportGmailService service = new SupportGmailService(properties, repository, cipher, builder.build());
        expectRefresh(server);
        server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/labels"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"labels\":[{\"id\":\"Label_processed\",\"name\":\"MesaSoporte/Procesado\"},"
                        + "{\"id\":\"Label_discarded\",\"name\":\"MesaSoporte/Descartado\"}]}", MediaType.APPLICATION_JSON));

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.readPending(5));
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        assertEquals("No existe la etiqueta Gmail requerida: MesaSoporte/Pendiente. Créala manualmente; no se modificó ningún mensaje.", error.getReason());
        server.verify();
    }

    @Test void modifiesOnlySupportLabelIdsAndPreservesOtherGmailLabels() {
        SupportGmailProperties properties=properties();SupportGmailTokenCipher cipher=new SupportGmailTokenCipher(properties);
        RestClient.Builder builder=RestClient.builder();MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        SupportGmailService service=new SupportGmailService(properties,repositoryWithToken(properties,cipher),cipher,builder.build());expectRefresh(server);
        server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/labels")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"labels\":[{\"id\":\"Lpending\",\"name\":\"MesaSoporte/Pendiente\"},{\"id\":\"Lprocessed\",\"name\":\"MesaSoporte/Procesado\"},{\"id\":\"Lresolved\",\"name\":\"MesaSoporte/Resuelto\"},{\"id\":\"Ldiscarded\",\"name\":\"MesaSoporte/Descartado\"}]}",MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/messages/incoming-1/modify")).andExpect(method(HttpMethod.POST))
                .andExpect(request-> {try {var json=new ObjectMapper().readTree(((ByteArrayOutputStream)request.getBody()).toByteArray());
                    assertEquals(List.of("Lprocessed"),new ObjectMapper().convertValue(json.get("addLabelIds"),List.class));
                    assertEquals(List.of("Lpending","Lresolved","Ldiscarded"),new ObjectMapper().convertValue(json.get("removeLabelIds"),List.class));
                }catch(Exception ex){throw new AssertionError(ex);}}).andRespond(withSuccess("{}",MediaType.APPLICATION_JSON));
        service.synchronizeMessageLabels("incoming-1","PROCESADO");server.verify();
    }

    @Test void modifiesTheWholeThreadAndKeepsOnlyTheResolvedSupportLabelId(){
        SupportGmailProperties properties=properties();SupportGmailTokenCipher cipher=new SupportGmailTokenCipher(properties);
        RestClient.Builder builder=RestClient.builder();MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        SupportGmailService service=new SupportGmailService(properties,repositoryWithToken(properties,cipher),cipher,builder.build());expectRefresh(server);
        server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/labels")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"labels\":[{\"id\":\"Lpending\",\"name\":\"MesaSoporte/Pendiente\"},{\"id\":\"Lprocessed\",\"name\":\"MesaSoporte/Procesado\"},{\"id\":\"Lresolved\",\"name\":\"MesaSoporte/Resuelto\"},{\"id\":\"Ldiscarded\",\"name\":\"MesaSoporte/Descartado\"}]}",MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/threads/thread-1/modify")).andExpect(method(HttpMethod.POST))
                .andExpect(request->{try{var json=new ObjectMapper().readTree(((ByteArrayOutputStream)request.getBody()).toByteArray());
                    assertEquals(List.of("Lresolved"),new ObjectMapper().convertValue(json.get("addLabelIds"),List.class));
                    assertEquals(List.of("Lpending","Lprocessed","Ldiscarded"),new ObjectMapper().convertValue(json.get("removeLabelIds"),List.class));
                    assertFalse(json.toString().contains("Lpersonal"));
                }catch(Exception ex){throw new AssertionError(ex);}}).andRespond(withSuccess("{}",MediaType.APPLICATION_JSON));
        service.synchronizeThreadLabels("thread-1","RESUELTO");server.verify();
    }

    @Test void reopeningThreadReplacesResolvedWithProcessedAndRepeatedCallsAreIdempotent(){
        SupportGmailProperties properties=properties();SupportGmailTokenCipher cipher=new SupportGmailTokenCipher(properties);
        RestClient.Builder builder=RestClient.builder();MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        SupportGmailService service=new SupportGmailService(properties,repositoryWithToken(properties,cipher),cipher,builder.build());expectRefresh(server);
        server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/labels")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"labels\":[{\"id\":\"Lpending\",\"name\":\"MesaSoporte/Pendiente\"},{\"id\":\"Lprocessed\",\"name\":\"MesaSoporte/Procesado\"},{\"id\":\"Lresolved\",\"name\":\"MesaSoporte/Resuelto\"},{\"id\":\"Ldiscarded\",\"name\":\"MesaSoporte/Descartado\"}]}",MediaType.APPLICATION_JSON));
        for(int i=0;i<2;i++)server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/threads/thread-reopen/modify"))
                .andExpect(method(HttpMethod.POST)).andExpect(request->{try{var json=new ObjectMapper().readTree(((ByteArrayOutputStream)request.getBody()).toByteArray());
                    assertEquals(List.of("Lprocessed"),new ObjectMapper().convertValue(json.get("addLabelIds"),List.class));
                    assertEquals(List.of("Lpending","Lresolved","Ldiscarded"),new ObjectMapper().convertValue(json.get("removeLabelIds"),List.class));
                }catch(Exception ex){throw new AssertionError(ex);}}).andRespond(withSuccess("{}",MediaType.APPLICATION_JSON));
        service.synchronizeThreadLabels("thread-reopen","PROCESADO");
        service.synchronizeThreadLabels("thread-reopen","PROCESADO");
        server.verify();
    }

    @Test void mapsResolvedDiscardedAndIgnoredMessagesToExactSupportLabelIds() {
        Map<String,List<String>> additions=Map.of("RESUELTO",List.of("Lresolved"),"DESCARTADO",List.of("Ldiscarded"),"SIN_ETIQUETA_SOPORTE",List.of());
        Map<String,List<String>> removals=Map.of("RESUELTO",List.of("Lpending","Lprocessed","Ldiscarded"),
                "DESCARTADO",List.of("Lpending","Lprocessed","Lresolved"),
                "SIN_ETIQUETA_SOPORTE",List.of("Lpending","Lprocessed","Lresolved","Ldiscarded"));
        String labels="{\"labels\":[{\"id\":\"Lpending\",\"name\":\"MesaSoporte/Pendiente\"},{\"id\":\"Lprocessed\",\"name\":\"MesaSoporte/Procesado\"},{\"id\":\"Lresolved\",\"name\":\"MesaSoporte/Resuelto\"},{\"id\":\"Ldiscarded\",\"name\":\"MesaSoporte/Descartado\"}]}";
        for(String state:additions.keySet()) {
            SupportGmailProperties properties=properties();SupportGmailTokenCipher cipher=new SupportGmailTokenCipher(properties);
            RestClient.Builder builder=RestClient.builder();MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
            SupportGmailService service=new SupportGmailService(properties,repositoryWithToken(properties,cipher),cipher,builder.build());expectRefresh(server);
            server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/labels")).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(labels,MediaType.APPLICATION_JSON));
            server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/messages/msg-"+state+"/modify")).andExpect(method(HttpMethod.POST))
                    .andExpect(request->{try{var json=new ObjectMapper().readTree(((ByteArrayOutputStream)request.getBody()).toByteArray());
                        assertEquals(additions.get(state),new ObjectMapper().convertValue(json.get("addLabelIds"),List.class));
                        assertEquals(removals.get(state),new ObjectMapper().convertValue(json.get("removeLabelIds"),List.class));
                    }catch(Exception ex){throw new AssertionError(ex);}}).andRespond(withSuccess("{}",MediaType.APPLICATION_JSON));
            service.synchronizeMessageLabels("msg-"+state,state);server.verify();
        }
    }

    @Test void requiresAllFourLabelsAndDoesNotModifyAnyMessageWhenOneIsMissing() {
        SupportGmailProperties properties=properties();SupportGmailTokenCipher cipher=new SupportGmailTokenCipher(properties);
        RestClient.Builder builder=RestClient.builder();MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        SupportGmailService service=new SupportGmailService(properties,repositoryWithToken(properties,cipher),cipher,builder.build());expectRefresh(server);
        server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/labels")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"labels\":[{\"id\":\"Lpending\",\"name\":\"MesaSoporte/Pendiente\"},{\"id\":\"Lprocessed\",\"name\":\"MesaSoporte/Procesado\"},{\"id\":\"Lresolved\",\"name\":\"MesaSoporte/Resuelto\"}]}",MediaType.APPLICATION_JSON));
        ResponseStatusException error=assertThrows(ResponseStatusException.class,()->service.synchronizeMessageLabels("incoming-1","RESUELTO"));
        assertEquals(HttpStatus.NOT_FOUND,error.getStatusCode());server.verify();
    }

    @Test void listsHistoryMessageAndLabelEventsWithoutChangingGmail() {
        SupportGmailProperties properties=properties();SupportGmailTokenCipher cipher=new SupportGmailTokenCipher(properties);
        SupportGmailService service;RestClient.Builder builder=RestClient.builder();MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        service=new SupportGmailService(properties,repositoryWithToken(properties,cipher),cipher,builder.build());expectRefresh(server);
        server.expect(requestTo("https://gmail.googleapis.com/gmail/v1/users/me/history?startHistoryId=100&maxResults=20&historyTypes=messageAdded&historyTypes=labelAdded"))
                .andExpect(method(HttpMethod.GET)).andRespond(withSuccess("""
                        {"historyId":"108","nextPageToken":"next","history":[
                          {"messages":[{"id":"m1","threadId":"t1"}],"messagesAdded":[{"message":{"id":"m2","threadId":"t1"}}],"labelsAdded":[{"message":{"id":"m3","threadId":"t2"}}]}]}
                        """,MediaType.APPLICATION_JSON));
        var page=service.listHistoryPage("100",null,20);
        assertEquals("108",page.historyId());assertEquals("next",page.nextPageToken());assertEquals(List.of("m1","m2","m3"),page.messageIds());server.verify();
    }

    private static SupportGmailProperties properties() {
        return new SupportGmailProperties(true, "oauth-client", "oauth-secret",
                "http://localhost:8080/api/support/gmail/callback", "practicainformatica1@gorearaucania.cl",
                Base64.getEncoder().encodeToString(new byte[32]));
    }

    private static SupportGmailRepository repositoryWithToken(SupportGmailProperties properties,
            SupportGmailTokenCipher cipher) {
        SupportGmailRepository repository = mock(SupportGmailRepository.class);
        when(repository.find()).thenReturn(Optional.of(new SupportGmailRepository.Credential(
                properties.mailbox(), cipher.encrypt("refresh-token"))));
        return repository;
    }

    private static void expectRefresh(MockRestServiceServer server) {
        server.expect(requestTo("https://oauth2.googleapis.com/token")).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"access_token\":\"refreshed\",\"expires_in\":3600}", MediaType.APPLICATION_JSON));
    }
}

