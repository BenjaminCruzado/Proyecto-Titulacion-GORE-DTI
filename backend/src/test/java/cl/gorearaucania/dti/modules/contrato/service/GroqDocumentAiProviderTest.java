package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;

import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.time.Duration;
import java.time.Instant;

class GroqDocumentAiProviderTest {
    private final ObjectMapper mapper=new ObjectMapper();

    @Test void selectionAndIncrementalCallsUseStructuredSchemaContracts(){
        RestClient.Builder builder=RestClient.builder().baseUrl("https://ai.test/v1");MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://ai.test/v1/chat/completions"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"type\":\"json_schema\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("rfcon_selection")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"clasificacion\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"max_completion_tokens\":321")))
                .andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"{\\\"documentos\\\":[]}\"}}]}",MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://ai.test/v1/chat/completions"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("rfcon_incremental")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"campos\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"evidencias\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("nunca uses estado AUSENTE")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("denominación tomada literalmente de un título o encabezado")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("cada redacción como alternativa INFERIDA independiente")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Si no hay datos concretos de contratos, devuelve \\\"contratos\\\": [].")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"max_completion_tokens\":700")))
                .andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"{\\\"licitacion\\\":null,\\\"contratos\\\":[]}\"}}]}",MediaType.APPLICATION_JSON));
        var provider=new GroqDocumentAiProvider(mapper,"test-key","qwen/qwen3.8-27b",700,321,builder.build(),1,0,98_304);
        var messages=List.of(new DocumentAiProvider.ConversationMessage("user","La respuesta debe estar en JSON válido."));
        provider.analyzeStructured(GroqDocumentAiProvider.SELECTION_SYSTEM,messages,DocumentAiProvider.StructuredOutputContract.SELECTION_CATALOG,DocumentAiProvider.AttemptObserver.noop());
        provider.analyzeStructured(GroqDocumentAiProvider.FOLDER_SYSTEM,messages,DocumentAiProvider.StructuredOutputContract.FOLDER_INCREMENTAL,DocumentAiProvider.AttemptObserver.noop());server.verify();
    }

    @Test void sendsTextUsingJsonModeAndParsesResponse(){
        RestClient.Builder builder=RestClient.builder().baseUrl("https://ai.test/v1");
        MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://ai.test/v1/chat/completions"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(header("Authorization","Bearer test-key"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("numeroContratoOrigen, permiteRenovacion")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("permiteRenovacion debe tener valor booleano true o false")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("La respuesta debe ser json válido")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("json_object")))
                .andRespond(withSuccess("""
                        {"choices":[{"message":{"content":"{\\"licitacion\\":null,\\"contratos\\":[]}"}}]}
                        """,MediaType.APPLICATION_JSON));
        var provider=new GroqDocumentAiProvider(mapper,"test-key","model-test",builder.build());
        var result=provider.analyze("file-1","bases.pdf","application/pdf","texto de prueba");
        assertTrue(result.path("licitacion").isNull());assertTrue(result.path("contratos").isArray());server.verify();
    }

    @Test void missingKeyFailsClosed(){
        RestClient.Builder builder=RestClient.builder().baseUrl("https://ai.test/v1");MockRestServiceServer.bindTo(builder).build();
        var provider=new GroqDocumentAiProvider(mapper," ","model-test",builder.build());
        var error=assertThrows(ResponseStatusException.class,()->provider.analyze("f","x.txt","text/plain","text"));
        assertEquals(503,error.getStatusCode().value());
    }

    @Test void conversationSendsCompactPriorStateAndCurrentGroupUsingJsonMode(){
        RestClient.Builder builder=RestClient.builder().baseUrl("https://ai.test/v1");MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://ai.test/v1/chat/completions"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Analizas un único documento y fragmento seleccionado por turno")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("La respuesta debe ser json válido")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Recepción de ofertas, En evaluación, Adjudicada, Desierta o Revocada")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("compacto validado")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("nuevo grupo")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("max_completion_tokens")))
                .andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"{\\\"licitacion\\\":null,\\\"contratos\\\":[]}\"}}]}",MediaType.APPLICATION_JSON));
        var provider=new GroqDocumentAiProvider(mapper,"test-key","model-test",3000,builder.build());
        var result=provider.analyzeConversation(java.util.List.of(new DocumentAiProvider.ConversationMessage("assistant","{compacto validado}"),new DocumentAiProvider.ConversationMessage("user","nuevo grupo")));
        assertTrue(result.path("licitacion").isNull());server.verify();
    }

    @Test void structuredSelectionUsesTheCatalogOnlyAndExplicitSelectionPrompt(){
        RestClient.Builder builder=RestClient.builder().baseUrl("https://ai.test/v1");MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://ai.test/v1/chat/completions"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("No se te entrega contenido documental")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("RELEVANCIA_DESCONOCIDA")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("La respuesta debe ser json válido")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("meta-only-catalog")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("SECRET_DOCUMENT_BODY"))))
                .andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"{\\\"documentos\\\":[{\\\"driveFileId\\\":\\\"f1\\\",\\\"clasificacion\\\":\\\"SELECCIONADO\\\",\\\"motivo\\\":\\\"Nombre de bases\\\"}]}\"}}]}",MediaType.APPLICATION_JSON));
        var provider=new GroqDocumentAiProvider(mapper,"test-key","model-test",2000,builder.build());
        var response=provider.analyzeStructured(GroqDocumentAiProvider.SELECTION_SYSTEM,List.of(new DocumentAiProvider.ConversationMessage("user","meta-only-catalog f1 Bases.pdf")),DocumentAiProvider.AttemptObserver.noop());
        assertEquals("SELECCIONADO",response.path("documentos").get(0).path("clasificacion").asText());server.verify();
    }

    @Test void structuredConsolidationAlsoIncludesExplicitJsonModeInstruction(){
        RestClient.Builder builder=RestClient.builder().baseUrl("https://ai.test/v1");MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://ai.test/v1/chat/completions"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("La respuesta debe ser json válido")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("etapa final de consolidación")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Nunca fusiones candidatos de nombre solo por similitud semántica")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("valorVigente")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("estado actual o vigente")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"valorVigente\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"max_completion_tokens\":4000")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("response_format")))
                .andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"{\\\"licitacion\\\":null,\\\"contratos\\\":[]}\"}}]}",MediaType.APPLICATION_JSON));
        var provider=new GroqDocumentAiProvider(mapper,"test-key","model-test",2000,builder.build());
        var result=provider.analyzeStructured(GroqDocumentAiProvider.CONSOLIDATION_SYSTEM,List.of(new DocumentAiProvider.ConversationMessage("assistant","{\\\"licitacion\\\":null,\\\"contratos\\\":[]}")),DocumentAiProvider.StructuredOutputContract.FOLDER_CONSOLIDATION,DocumentAiProvider.AttemptObserver.noop());
        assertTrue(result.path("contratos").isArray());server.verify();
    }

    @Test void invalidJsonShapeIsRejected(){
        RestClient.Builder builder=RestClient.builder().baseUrl("https://ai.test/v1");
        MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://ai.test/v1/chat/completions")).andRespond(withSuccess("""
                {"choices":[{"message":{"content":"{\\"licitacion\\":null}"}}]}
                """,MediaType.APPLICATION_JSON));
        var provider=new GroqDocumentAiProvider(mapper,"test-key","model-test",builder.build());
        var error=assertThrows(ResponseStatusException.class,()->provider.analyze("f","x.txt","text/plain","text"));
        assertEquals(502,error.getStatusCode().value());server.verify();
    }

    @Test void pausesRecoverablyWhen429HasNoReliableResetInsteadOfRetryingBlindly(){
        RestClient.Builder builder=RestClient.builder().baseUrl("https://ai.test/v1");MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://ai.test/v1/chat/completions")).andRespond(withStatus(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS));
        var provider=new GroqDocumentAiProvider(mapper,"test-key","model-test",1000,builder.build(),3,0);
        var events=new java.util.ArrayList<String>();
        var observer=new DocumentAiProvider.AttemptObserver(){public long started(int attempt,java.util.List<DocumentAiProvider.ConversationMessage> messages){events.add("start"+attempt);return attempt;}
            public void completed(long sequence,tools.jackson.databind.JsonNode response){events.add("done"+sequence);}
            public void failed(long sequence,RuntimeException error,boolean willRetry){events.add("error"+sequence+":"+willRetry);}};
        var deferred=assertThrows(QuotaDeferredException.class,()->provider.analyzeConversation(java.util.List.of(new DocumentAiProvider.ConversationMessage("user","fixture")),observer));
        assertFalse(deferred.waitKnown());assertNull(deferred.resumeAt());assertEquals("RATE_LIMIT",deferred.dimension());
        assertEquals(java.util.List.of("start1","error1:false"),events);server.verify();
    }

    @Test void oversizedOtpmRequestIsNotRetriedAndIsClassifiedSeparately(){
        RestClient.Builder builder=RestClient.builder().baseUrl("https://ai.test/v1");MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://ai.test/v1/chat/completions")).andRespond(withStatus(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS)
                .contentType(MediaType.APPLICATION_JSON).body("{\"error\":{\"message\":\"Request too large for model on output tokens per minute (OTPM): Limit 1000, Requested 1923\"}}"));
        var provider=new GroqDocumentAiProvider(mapper,"test-key","model-test",700,builder.build(),3,0);var failures=new java.util.ArrayList<Boolean>();
        var observer=new DocumentAiProvider.AttemptObserver(){public long started(int n,List<DocumentAiProvider.ConversationMessage> m){return n;}public void completed(long s,tools.jackson.databind.JsonNode r){}public void failed(long s,RuntimeException e,boolean retry){failures.add(retry);}};
        var error=assertThrows(AnalysisErrorCatalog.OutputBudgetExceededException.class,()->provider.analyzeConversation(List.of(new DocumentAiProvider.ConversationMessage("user","fixture")),observer));
        assertEquals(1000,error.limit);assertEquals(1923,error.requested);assertEquals(List.of(false),failures);
        assertEquals("AI_OUTPUT_BUDGET_EXCEEDED",AnalysisErrorCatalog.classify(AnalysisErrorCatalog.Stage.SOLICITUD_PROVEEDOR,error).code());server.verify();
    }

    @Test void temporaryOtpmQuotaHonorsRetryAfterAndRetriesUnchangedRequest(){
        RestClient.Builder builder=RestClient.builder().baseUrl("https://ai.test/v1");MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://ai.test/v1/chat/completions")).andRespond(withStatus(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS).header("Retry-After","0")
                .contentType(MediaType.APPLICATION_JSON).body("{\"error\":{\"message\":\"Output tokens per minute: Limit 1000, Used 950, Requested 439\"}}"));
        server.expect(requestTo("https://ai.test/v1/chat/completions")).andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"{\\\"licitacion\\\":null,\\\"contratos\\\":[]}\"}}]}",MediaType.APPLICATION_JSON));
        var provider=new GroqDocumentAiProvider(mapper,"test-key","model-test",700,builder.build(),2,0);var attempts=new java.util.concurrent.atomic.AtomicInteger();
        var observer=new DocumentAiProvider.AttemptObserver(){public long started(int n,List<DocumentAiProvider.ConversationMessage> m){attempts.incrementAndGet();return n;}public void completed(long s,tools.jackson.databind.JsonNode r){}public void failed(long s,RuntimeException e,boolean retry){assertTrue(retry);}};
        assertTrue(provider.analyzeConversation(List.of(new DocumentAiProvider.ConversationMessage("user","fixture")),observer).path("contratos").isArray());assertEquals(2,attempts.get());server.verify();
    }

    @Test void itpm429UsesProviderBodyWaitAddsSafetyMarginAndRecordsSafeMetadata(){
        RestClient.Builder builder=RestClient.builder().baseUrl("https://ai.test/v1");MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://ai.test/v1/chat/completions")).andRespond(withStatus(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS)
                .contentType(MediaType.APPLICATION_JSON).body("{\"error\":{\"message\":\"Input tokens per minute (ITPM): Limit 7000, Used 6800, Requested 600. Please try again in 2.5s.\"}}"));
        server.expect(requestTo("https://ai.test/v1/chat/completions")).andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"{\\\"licitacion\\\":null,\\\"contratos\\\":[]}\"}}]}",MediaType.APPLICATION_JSON));
        var waits=new java.util.ArrayList<Long>();var retryMetadata=new java.util.concurrent.atomic.AtomicReference<tools.jackson.databind.JsonNode>();
        var provider=new GroqDocumentAiProvider(mapper,"test-key","model-test",700,700,builder.build(),2,100,98_304,5500,10_000,500,waits::add,()->0);
        var observer=new DocumentAiProvider.AttemptObserver(){public long started(int n,List<DocumentAiProvider.ConversationMessage> m){return n;}public void completed(long s,tools.jackson.databind.JsonNode r){}
            public void failed(long s,RuntimeException e,boolean retry){fail("metadata callback expected");}
            public void failedWithMetadata(long s,RuntimeException e,boolean retry,tools.jackson.databind.JsonNode metadata){assertTrue(retry,metadata.toString());retryMetadata.set(metadata);}};
        assertTrue(provider.analyzeConversation(List.of(new DocumentAiProvider.ConversationMessage("user","fixture")),observer).path("contratos").isArray());
        assertEquals(List.of(3000L),waits);assertEquals("ITPM",retryMetadata.get().path("rateLimitType").asText());assertEquals(7000,retryMetadata.get().path("rateLimitTokens").asInt());
        assertEquals(600,retryMetadata.get().path("requestedTokens").asInt());assertEquals(3000,retryMetadata.get().path("retryDelayMillis").asLong());server.verify();
    }

    @Test void itpmWaitIgnoresTheUnrelatedDailyRequestsResetHeader(){
        RestClient.Builder builder=RestClient.builder().baseUrl("https://ai.test/v1");MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://ai.test/v1/chat/completions")).andRespond(withStatus(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS)
                .header("Retry-After","0").header("x-ratelimit-reset-tokens","5s").header("x-ratelimit-reset-requests","1h54m26s")
                .contentType(MediaType.APPLICATION_JSON).body("{\"error\":{\"message\":\"Input tokens per minute (ITPM): Limit 7000, Used 6800, Requested 600\"}}"));
        server.expect(requestTo("https://ai.test/v1/chat/completions")).andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"{\\\"licitacion\\\":null,\\\"contratos\\\":[]}\"}}]}",MediaType.APPLICATION_JSON));
        var waits=new java.util.ArrayList<Long>();var provider=new GroqDocumentAiProvider(mapper,"test-key","model-test",700,700,builder.build(),2,100,98_304,5500,10_000,500,waits::add,()->0);
        assertTrue(provider.analyzeConversation(List.of(new DocumentAiProvider.ConversationMessage("user","fixture"))).path("contratos").isArray());
        assertEquals(List.of(5500L),waits);server.verify();
    }

    @Test void tpd429BeyondAutomaticWaitPausesWithoutRetryOrInventedSleep(){
        RestClient.Builder builder=RestClient.builder().baseUrl("https://ai.test/v1");MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://ai.test/v1/chat/completions")).andRespond(withStatus(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS)
                .contentType(MediaType.APPLICATION_JSON).body("{\"error\":{\"message\":\"Tokens per day (TPD): Limit 200000, Used 198803, Requested 2418. Please try again in 8m47.472s.\"}}"));
        var provider=new GroqDocumentAiProvider(mapper,"test-key","qwen/qwen3.8-27b",700,700,builder.build(),3,100,98_304,5500,60_000,500,wait->{fail("long TPD reset must be recoverable, not slept automatically");},()->0);
        var retryMetadata=new java.util.concurrent.atomic.AtomicReference<tools.jackson.databind.JsonNode>();var observed=new java.util.concurrent.atomic.AtomicReference<String>();var resumedAt=new java.util.concurrent.atomic.AtomicReference<java.time.Instant>();
        var error=assertThrows(QuotaDeferredException.class,()->provider.analyzeConversation(List.of(new DocumentAiProvider.ConversationMessage("user","fixture")),new DocumentAiProvider.AttemptObserver(){
            public long started(int n,List<DocumentAiProvider.ConversationMessage> m){return n;}public void completed(long s,tools.jackson.databind.JsonNode r){}
            public void failed(long s,RuntimeException e,boolean retry){}public void failedWithMetadata(long s,RuntimeException e,boolean retry,tools.jackson.databind.JsonNode metadata){assertFalse(retry);retryMetadata.set(metadata);}
            public void quotaWaitStarted(String dimension,java.time.Instant resume,boolean known){observed.set(dimension);resumedAt.set(resume);assertTrue(known);}
        }));
        assertEquals("TPD",error.dimension());assertTrue(error.waitKnown());assertEquals("TPD",observed.get());assertNotNull(resumedAt.get());assertEquals("TPD",retryMetadata.get().path("rateLimitType").asText());assertFalse(retryMetadata.get().path("retryScheduled").asBoolean());server.verify();
    }

    @Test void tpdHeaderResetLongerThanOneHourIsPreservedWithoutSleeping(){
        RestClient.Builder builder=RestClient.builder().baseUrl("https://ai.test/v1");MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://ai.test/v1/chat/completions")).andRespond(withStatus(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS)
                .header("Retry-After","86399.5").contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":{\"message\":\"Tokens per day (TPD): Limit 200000, Used 198803, Requested 2418\"}}"));
        var provider=new GroqDocumentAiProvider(mapper,"test-key","qwen/qwen3.8-27b",700,700,builder.build(),3,100,98_304,5500,60_000,500,wait->{fail("a provider reset beyond the automatic wait must pause");},()->0);
        Instant before=Instant.now();var error=assertThrows(QuotaDeferredException.class,()->provider.analyzeConversation(List.of(new DocumentAiProvider.ConversationMessage("user","fixture"))));Instant after=Instant.now();
        assertEquals("TPD",error.dimension());assertTrue(error.waitKnown());assertNotNull(error.resumeAt());
        assertTrue(!error.resumeAt().isBefore(before.plus(Duration.ofHours(23).plusMinutes(59))));assertTrue(!error.resumeAt().isAfter(after.plus(Duration.ofHours(24).plusSeconds(1))));server.verify();
    }

    @Test void itpmSingleRequestOverLimitIsSplitCandidateAndNotRetried(){
        RestClient.Builder builder=RestClient.builder().baseUrl("https://ai.test/v1");MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://ai.test/v1/chat/completions")).andRespond(withStatus(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS)
                .contentType(MediaType.APPLICATION_JSON).body("{\"error\":{\"message\":\"Request too large on input tokens per minute (ITPM): Limit 7000, Requested 7200\"}}"));
        var provider=new GroqDocumentAiProvider(mapper,"test-key","model-test",700,builder.build(),3,0);var retries=new java.util.ArrayList<Boolean>();
        var error=assertThrows(AnalysisErrorCatalog.InputBudgetExceededException.class,()->provider.analyzeConversation(List.of(new DocumentAiProvider.ConversationMessage("user","fixture")),
                new DocumentAiProvider.AttemptObserver(){public long started(int n,List<DocumentAiProvider.ConversationMessage> m){return n;}public void completed(long s,tools.jackson.databind.JsonNode r){}public void failed(long s,RuntimeException e,boolean retry){retries.add(retry);}}));
        assertEquals(7000,error.limit);assertEquals(7200,error.requested);assertEquals(List.of(false),retries);assertEquals("AI_INPUT_BUDGET_EXCEEDED",AnalysisErrorCatalog.classify(AnalysisErrorCatalog.Stage.SOLICITUD_PROVEEDOR,error).code());server.verify();
    }

    @Test void retryWaitAboveConfiguredMaximumPausesInsteadOfRetryingEarly(){
        RestClient.Builder builder=RestClient.builder().baseUrl("https://ai.test/v1");MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://ai.test/v1/chat/completions")).andRespond(withStatus(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS)
                .contentType(MediaType.APPLICATION_JSON).body("{\"error\":{\"message\":\"Limit requests per minute. Please try again in 2m.\"}}"));
        var provider=new GroqDocumentAiProvider(mapper,"test-key","model-test",700,700,builder.build(),3,100,98_304,5500,1000,500,wait->{fail("must not sleep or retry past the configured maximum");},()->0);
        var retries=new java.util.ArrayList<tools.jackson.databind.JsonNode>();
        assertThrows(QuotaDeferredException.class,()->provider.analyzeConversation(List.of(new DocumentAiProvider.ConversationMessage("user","fixture")),
                new DocumentAiProvider.AttemptObserver(){public long started(int n,List<DocumentAiProvider.ConversationMessage> m){return n;}public void completed(long s,tools.jackson.databind.JsonNode r){}public void failed(long s,RuntimeException e,boolean retry){}
                    public void failedWithMetadata(long s,RuntimeException e,boolean retry,tools.jackson.databind.JsonNode metadata){assertFalse(retry);retries.add(metadata);}}));
        assertEquals(1,retries.size());assertEquals("WAIT_EXCEEDS_CONFIGURED_MAXIMUM",retries.getFirst().path("retrySuppressedReason").asText());assertEquals(120_500,retries.getFirst().path("retryDelayMillis").asLong());server.verify();
    }

    @Test void exponentialBackoffAddsJitterAndStopsAtConfiguredAttemptCount(){
        RestClient.Builder builder=RestClient.builder().baseUrl("https://ai.test/v1");MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        for(int i=0;i<3;i++)server.expect(requestTo("https://ai.test/v1/chat/completions")).andRespond(withStatus(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE));
        var waits=new java.util.ArrayList<Long>();var provider=new GroqDocumentAiProvider(mapper,"test-key","model-test",700,700,builder.build(),3,100,98_304,5500,10_000,0,waits::add,()->25);
        assertThrows(ResponseStatusException.class,()->provider.analyzeConversation(List.of(new DocumentAiProvider.ConversationMessage("user","fixture"))));
        assertEquals(List.of(125L,225L),waits);server.verify();
    }

    @Test void recordsSafeTokenUsageAndQuotaHeaders(){
        RestClient.Builder builder=RestClient.builder().baseUrl("https://ai.test/v1");MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://ai.test/v1/chat/completions")).andRespond(withSuccess("{\"usage\":{\"prompt_tokens\":45,\"completion_tokens\":80,\"total_tokens\":125},\"choices\":[{\"message\":{\"content\":\"{\\\"licitacion\\\":null,\\\"contratos\\\":[]}\"}}]}",MediaType.APPLICATION_JSON).header("x-ratelimit-remaining-tokens","900"));
        var provider=new GroqDocumentAiProvider(mapper,"test-key","model-test",700,builder.build());var metadata=new java.util.concurrent.atomic.AtomicReference<tools.jackson.databind.JsonNode>();
        var observer=new DocumentAiProvider.AttemptObserver(){public long started(int n,List<DocumentAiProvider.ConversationMessage> m){return n;}public void completed(long s,tools.jackson.databind.JsonNode r){}public void completedWithMetadata(long s,tools.jackson.databind.JsonNode r,tools.jackson.databind.JsonNode m){metadata.set(m);}public void failed(long s,RuntimeException e,boolean retry){}};
        provider.analyzeConversation(List.of(new DocumentAiProvider.ConversationMessage("user","fixture")),observer);
        assertEquals(80,metadata.get().path("completion_tokens").asInt());assertEquals("900",metadata.get().path("x-ratelimit-remaining-tokens").asText());assertEquals(700,metadata.get().path("maxCompletionTokensSolicitados").asInt());server.verify();
    }

    @Test void permanent400IsNotRetried(){
        RestClient.Builder builder=RestClient.builder().baseUrl("https://ai.test/v1");MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://ai.test/v1/chat/completions"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("La respuesta debe ser json válido")))
                .andRespond(withStatus(org.springframework.http.HttpStatus.BAD_REQUEST));
        var provider=new GroqDocumentAiProvider(mapper,"test-key","model-test",1000,builder.build(),3,0);
        var observed=new java.util.ArrayList<RuntimeException>();var observer=new DocumentAiProvider.AttemptObserver(){public long started(int attempt,List<DocumentAiProvider.ConversationMessage> messages){return attempt;}
            public void completed(long sequence,tools.jackson.databind.JsonNode response){}
            public void failed(long sequence,RuntimeException error,boolean willRetry){assertEquals(1,sequence);assertFalse(willRetry);observed.add(error);}};
        var error=assertThrows(ResponseStatusException.class,()->provider.analyzeConversation(List.of(new DocumentAiProvider.ConversationMessage("user","fixture")),observer));
        assertEquals(502,error.getStatusCode().value());server.verify();
        assertEquals(1,observed.size());var failure=AnalysisErrorCatalog.classify(AnalysisErrorCatalog.Stage.SOLICITUD_PROVEEDOR,observed.getFirst());
        assertEquals("AI_PROVIDER_HTTP_ERROR",failure.code());assertEquals(400,failure.httpStatus());assertEquals(AnalysisErrorCatalog.Stage.SOLICITUD_PROVEEDOR,failure.stage());
    }

    @Test void retries5xxOnlyUpToConfiguredMaximum(){
        RestClient.Builder builder=RestClient.builder().baseUrl("https://ai.test/v1");MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        for(int i=0;i<3;i++)server.expect(requestTo("https://ai.test/v1/chat/completions")).andRespond(withStatus(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE));
        var provider=new GroqDocumentAiProvider(mapper,"test-key","model-test",1000,builder.build(),3,0);var errors=new java.util.concurrent.atomic.AtomicInteger();
        var observer=new DocumentAiProvider.AttemptObserver(){public long started(int attempt,java.util.List<DocumentAiProvider.ConversationMessage> messages){return attempt;}
            public void completed(long sequence,tools.jackson.databind.JsonNode response){}
            public void failed(long sequence,RuntimeException error,boolean willRetry){errors.incrementAndGet();}};
        assertThrows(ResponseStatusException.class,()->provider.analyzeConversation(java.util.List.of(new DocumentAiProvider.ConversationMessage("user","fixture")),observer));
        assertEquals(3,errors.get());server.verify();
    }

    @Test void retriesConnectionFailureOnTheSameConversationRequest(){
        RestClient.Builder builder=RestClient.builder().baseUrl("https://ai.test/v1");MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://ai.test/v1/chat/completions")).andRespond(withException(new java.io.IOException("connection reset fixture")));
        server.expect(requestTo("https://ai.test/v1/chat/completions")).andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"{\\\"licitacion\\\":null,\\\"contratos\\\":[]}\"}}]}",MediaType.APPLICATION_JSON));
        var provider=new GroqDocumentAiProvider(mapper,"test-key","model-test",1000,builder.build(),2,0);
        var attempts=new java.util.concurrent.atomic.AtomicInteger();var observer=new DocumentAiProvider.AttemptObserver(){public long started(int attempt,java.util.List<DocumentAiProvider.ConversationMessage> messages){attempts.incrementAndGet();return attempt;}
            public void completed(long sequence,tools.jackson.databind.JsonNode response){}
            public void failed(long sequence,RuntimeException error,boolean willRetry){assertTrue(willRetry);}};
        assertTrue(provider.analyzeConversation(java.util.List.of(new DocumentAiProvider.ConversationMessage("user","same input")),observer).path("contratos").isArray());
        assertEquals(2,attempts.get());server.verify();
    }

    @Test void rejectsOversizedSerializedRequestBeforeHttpCall(){
        RestClient.Builder builder=RestClient.builder().baseUrl("https://ai.test/v1");MockRestServiceServer.bindTo(builder).build();
        var provider=new GroqDocumentAiProvider(mapper,"test-key","model-test",1000,builder.build(),3,0,1024);
        assertThrows(AnalysisErrorCatalog.RequestPayloadTooLargeException.class,()->provider.analyzeConversation(java.util.List.of(new DocumentAiProvider.ConversationMessage("user","x".repeat(300)))));
    }

    @Test void truncatedCompletionIsIdentifiedAndNotRetriedByAdapter(){
        RestClient.Builder builder=RestClient.builder().baseUrl("https://ai.test/v1");MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://ai.test/v1/chat/completions")).andRespond(withSuccess("""
                {"choices":[{"finish_reason":"length","message":{"content":"{\\"licitacion\\":null"}}]}
                """,MediaType.APPLICATION_JSON));
        var provider=new GroqDocumentAiProvider(mapper,"test-key","model-test",1000,builder.build(),3,0);
        assertThrows(AnalysisErrorCatalog.ResponseTruncatedException.class,()->provider.analyzeConversation(java.util.List.of(new DocumentAiProvider.ConversationMessage("user","fixture"))));server.verify();
    }

    @Test void malformedJsonRetriesSameRequestOnceThenParsesResponse(){
        RestClient.Builder builder=RestClient.builder().baseUrl("https://ai.test/v1");MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        for(int i=0;i<1;i++)server.expect(requestTo("https://ai.test/v1/chat/completions")).andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"{bad\"}}]}",MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://ai.test/v1/chat/completions")).andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"{\\\"licitacion\\\":null,\\\"contratos\\\":[]}\"}}]}",MediaType.APPLICATION_JSON));
        var provider=new GroqDocumentAiProvider(mapper,"test-key","model-test",1000,builder.build(),3,0);
        var answer=provider.analyzeConversation(java.util.List.of(new DocumentAiProvider.ConversationMessage("user","fixture")));
        assertTrue(answer.path("contratos").isArray());server.verify();
    }
}
