package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.*;

import java.net.SocketTimeoutException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.server.ResponseStatusException;

class AnalysisErrorCatalogTest {
    @Test void classifiesMissingProviderConfigurationWithoutLosingStage() {
        var result = AnalysisErrorCatalog.classify(AnalysisErrorCatalog.Stage.CONFIGURACION_PROVEEDOR,
                new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "El análisis documental no está configurado. Define GROQ_API_KEY en el entorno del backend."));
        assertEquals("AI_PROVIDER_NOT_CONFIGURED", result.code());
        assertEquals(AnalysisErrorCatalog.Stage.CONFIGURACION_PROVEEDOR, result.stage());
        assertEquals(503, result.httpStatus(), "This is the API's service-unavailable response; it is not a Groq response.");
    }

    @Test void preservesProviderHttpStatusForRateLimitAndSanitizesBody() {
        var exception = HttpClientErrorException.create(HttpStatus.TOO_MANY_REQUESTS, "rate limited",
                org.springframework.http.HttpHeaders.EMPTY,
                "token=secret-body https://private.invalid/path".getBytes(java.nio.charset.StandardCharsets.UTF_8),
                java.nio.charset.StandardCharsets.UTF_8);
        var result = AnalysisErrorCatalog.classify(AnalysisErrorCatalog.Stage.SOLICITUD_PROVEEDOR, exception);
        assertEquals("AI_PROVIDER_RATE_LIMIT", result.code());
        assertEquals(429, result.httpStatus());
        assertFalse(result.technicalDetail().contains("secret-body"));
        assertFalse(result.technicalDetail().contains("private.invalid"));
    }

    @Test void preservesSanitizedProviderMessageAndClassifiesCommonHttpStatuses() {
        var unauthorized = org.springframework.web.client.HttpClientErrorException.create(
                HttpStatus.UNAUTHORIZED, "unauthorized", org.springframework.http.HttpHeaders.EMPTY,
                "{\"error\":{\"message\":\"Invalid API key gsk_abcdefghijklmnop\"}}".getBytes(java.nio.charset.StandardCharsets.UTF_8),
                java.nio.charset.StandardCharsets.UTF_8);
        var authFailure = AnalysisErrorCatalog.classify(AnalysisErrorCatalog.Stage.SOLICITUD_PROVEEDOR, unauthorized);
        assertEquals("AI_PROVIDER_AUTH_FAILED", authFailure.code());
        assertEquals(401, authFailure.httpStatus());
        assertTrue(authFailure.technicalDetail().contains("Invalid API key"));
        assertFalse(authFailure.technicalDetail().contains("gsk_abcdefghijklmnop"));

        assertHttpStatus(HttpStatus.BAD_REQUEST, "AI_PROVIDER_HTTP_ERROR");
        assertHttpStatus(HttpStatus.TOO_MANY_REQUESTS, "AI_PROVIDER_RATE_LIMIT");
        assertHttpStatus(HttpStatus.SERVICE_UNAVAILABLE, "AI_PROVIDER_HTTP_ERROR");
    }

    private static void assertHttpStatus(HttpStatus status, String expectedCode) {
        var response = org.springframework.web.client.HttpClientErrorException.create(status, "fixture",
                org.springframework.http.HttpHeaders.EMPTY, "{}".getBytes(java.nio.charset.StandardCharsets.UTF_8),
                java.nio.charset.StandardCharsets.UTF_8);
        var failure = AnalysisErrorCatalog.classify(AnalysisErrorCatalog.Stage.SOLICITUD_PROVEEDOR, response);
        assertEquals(expectedCode, failure.code());
        assertEquals(status.value(), failure.httpStatus());
    }

    @Test void classifiesTimeoutAndConnectionFailures() {
        var timeout = AnalysisErrorCatalog.classify(AnalysisErrorCatalog.Stage.SOLICITUD_PROVEEDOR,
                new IllegalStateException("request failed", new SocketTimeoutException("read timed out")));
        assertEquals("AI_PROVIDER_TIMEOUT", timeout.code());
        var connection = AnalysisErrorCatalog.classify(AnalysisErrorCatalog.Stage.SOLICITUD_PROVEEDOR,
                new java.io.IOException("connection reset"));
        assertEquals("AI_PROVIDER_CONNECTION_FAILED", connection.code());
    }

    @Test void distinguishesAnEmptyProviderResponseFromMalformedJson() {
        var empty = AnalysisErrorCatalog.classify(AnalysisErrorCatalog.Stage.SOLICITUD_PROVEEDOR,
                new IllegalArgumentException("empty AI response"));
        assertEquals("AI_RESPONSE_EMPTY", empty.code());
        assertEquals(AnalysisErrorCatalog.Stage.VALIDACION_RESPUESTA, empty.stage());
    }

    @Test void distinguishesContextPersistenceAndDocumentStages() {
        assertEquals("ANALYSIS_CONTEXT_INVALID", AnalysisErrorCatalog.classify(
                AnalysisErrorCatalog.Stage.CONSTRUCCION_CONTEXTO, new IllegalStateException("invalid context")).code());
        assertEquals("ANALYSIS_PERSISTENCE_FAILED", AnalysisErrorCatalog.classify(
                AnalysisErrorCatalog.Stage.PERSISTENCIA, new IllegalStateException("write failed")).code());
        assertEquals("ANALYSIS_DOCUMENT_INVALID", AnalysisErrorCatalog.classify(
                AnalysisErrorCatalog.Stage.VALIDACION_DOCUMENTO, new IllegalStateException("stale document")).code());
        assertEquals("AI_REQUEST_PREPARATION_FAILED", AnalysisErrorCatalog.classify(
                AnalysisErrorCatalog.Stage.PREPARACION_SOLICITUD, new IllegalStateException("payload preparation failed")).code());
        assertEquals("AI_RESPONSE_INVALID", AnalysisErrorCatalog.classify(
                AnalysisErrorCatalog.Stage.SOLICITUD_PROVEEDOR, new IllegalArgumentException("invalid JSON shape")).code());
    }

    @Test void redactsCredentialsAndUrlsFromSafeTechnicalMessage() {
        var result = AnalysisErrorCatalog.classify(AnalysisErrorCatalog.Stage.FINALIZACION,
                new IllegalStateException("api_key=gsk_abcdefghijklmnop bearer abcdefghijklmnop https://host.invalid/secret"));
        assertFalse(result.technicalDetail().contains("gsk_abcdefghijklmnop"));
        assertFalse(result.technicalDetail().contains("abcdefghijklmnop"));
        assertFalse(result.technicalDetail().contains("host.invalid"));
        assertTrue(result.technicalDetail().contains("[REDACTADO]") || result.technicalDetail().contains("[URL OMITIDA]"));
    }
}
