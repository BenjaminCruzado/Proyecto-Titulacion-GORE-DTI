package cl.gorearaucania.dti.modules.soporte.gmail;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GmailMessageParserTest {
    private final GmailMessageParser parser = new GmailMessageParser();

    @Test void extractsHeadersReceivedDateAndPlainTextFromNestedMultipart() {
        String body = Base64.getUrlEncoder().withoutPadding().encodeToString("Solicitud de prueba ñ".getBytes(StandardCharsets.UTF_8));
        Map<String, Object> payload = Map.of("headers", List.of(
                Map.of("name", "From", "value", "Prueba <origen@example.org>"),
                Map.of("name", "Subject", "value", "Consulta de prueba")),
                "mimeType", "multipart/mixed", "parts", List.of(Map.of("mimeType", "multipart/alternative",
                        "parts", List.of(Map.of("mimeType", "text/plain", "body", Map.of("data", body))))));
        GmailMessageParser.Message parsed = parser.parse(Map.of("payload", payload, "internalDate", 1_700_000_000_000L));
        assertEquals("Prueba <origen@example.org>", parsed.sender());
        assertEquals("Consulta de prueba", parsed.subject());
        assertEquals("Solicitud de prueba ñ", parsed.body());
        assertEquals(1_700_000_000L, parsed.receivedAt().getEpochSecond());
    }

    @Test void parsesOriginalSentDateFromGmailDateHeaderSeparatelyFromMailboxReceiptTime() {
        GmailMessageParser.Message parsed = parser.parse(Map.of("payload", Map.of("headers", List.of(
                Map.of("name", "Date", "value", "Tue, 9 Dec 2025 09:00:00 -0300"))),
                "internalDate", "1765285200000"));
        assertEquals(Instant.parse("2025-12-09T12:00:00Z"), parsed.sentAt());
        assertEquals(Instant.ofEpochMilli(1765285200000L), parsed.receivedAt());
    }

    @Test void prefersRecognizedForwardedMessageDateOverForwardingDateHeader() {
        String body = String.join("\n", "---------- Forwarded message ---------", "From: Persona <persona@example.org>",
                "Date: Tue, 9 Dec 2025 09:00:00 -0300", "Subject: Original", "", "Mensaje");
        String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(body.getBytes(StandardCharsets.UTF_8));
        GmailMessageParser.Message parsed = parser.parse(Map.of("payload", Map.of("headers", List.of(
                Map.of("name", "Date", "value", "Wed, 10 Dec 2025 15:00:00 -0300"),
                Map.of("name", "Content-Type", "value", "text/plain")), "mimeType", "text/plain",
                "body", Map.of("data", encoded))));
        assertEquals(Instant.parse("2025-12-09T12:00:00Z"), parsed.sentAt());
        assertEquals("Persona <persona@example.org>", parsed.originalSender());
    }

    @Test void leavesOriginalSentDateUnavailableWhenRecognizedForwardHasNoReliableDate() {
        String body = String.join("\n", "---------- Forwarded message ---------", "From: Persona <persona@example.org>",
                "Date: ayer", "Subject: Original", "", "Mensaje");
        String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(body.getBytes(StandardCharsets.UTF_8));
        GmailMessageParser.Message parsed = parser.parse(Map.of("payload", Map.of("headers", List.of(
                Map.of("name", "Date", "value", "Wed, 10 Dec 2025 15:00:00 -0300"),
                Map.of("name", "Content-Type", "value", "text/plain")), "mimeType", "text/plain",
                "body", Map.of("data", encoded)), "internalDate", "1765393200000"));
        assertEquals(null, parsed.sentAt());
        assertEquals(Instant.ofEpochMilli(1765393200000L), parsed.receivedAt());
    }

    @Test void usesHtmlBodyWhenPlainTextPartIsAbsent() {
        String body = Base64.getUrlEncoder().withoutPadding().encodeToString(
                "<p>Hola <b>GORE</b></p><p>Segunda línea<br>continúa</p><script>alert(1)</script>"
                        .getBytes(StandardCharsets.UTF_8));
        GmailMessageParser.Message parsed = parser.parse(Map.of("payload", Map.of("mimeType", "text/html",
                "body", Map.of("data", body))));
        assertTrue(parsed.body().contains("Hola GORE"));
        assertTrue(parsed.body().contains("Segunda línea\ncontinúa"));
        assertTrue(!parsed.body().contains("<script>") && !parsed.body().contains("alert(1)"));
    }

    @Test void readsInternalDateWhenGmailReturnsJsonInt64String() {
        GmailMessageParser.Message parsed = parser.parse(Map.of("payload", Map.of(),
                "internalDate", "1700000000000"));
        assertEquals(1_700_000_000L, parsed.receivedAt().getEpochSecond());
    }

    @Test void extractsRfcMessageIdForExactOutgoingCorrelation() {
        GmailMessageParser.Message parsed = parser.parse(Map.of("payload", Map.of("headers", List.of(
                Map.of("name", "Message-ID", "value", "<outgoing-123@gorearaucania.cl>")))));
        assertEquals("<outgoing-123@gorearaucania.cl>", parsed.rfcMessageId());
    }

    @Test void decodesMimeEncodedHeaders() {
        GmailMessageParser.Message parsed = parser.parse(Map.of("payload", Map.of("headers", List.of(
                Map.of("name", "From", "value", "=?UTF-8?Q?Jos=C3=A9?= <jose@example.org>"),
                Map.of("name", "Subject", "value", "=?UTF-8?B?Q29uc3VsdGEgZGUgcHJ1ZWJh?=")))));
        assertEquals("José <jose@example.org>", parsed.sender());
        assertEquals("Consulta de prueba", parsed.subject());
    }

    @Test void takesOriginalAddressFromXOriginalFromAndKeepsOuterFrom() {
        GmailMessageParser.Message parsed = parser.parse(Map.of("payload", Map.of("headers", List.of(
                Map.of("name", "From", "value", "BENJAMIN via soporte <soporte@gorearaucania.cl>"),
                Map.of("name", "X-Original-From", "value", "BENJAMIN JARED CRUZADO FUENTES <b.cruzado01@ufromail.cl>")))));
        assertEquals("BENJAMIN via soporte <soporte@gorearaucania.cl>", parsed.sender());
        assertEquals("b.cruzado01@ufromail.cl", parsed.originalSender());
    }

    @Test void keepsCurrentForwardedBlockFallbackWhenXOriginalFromIsAbsent() {
        String body = "---------- Forwarded message ---------\nFrom: Persona Original <original@example.org>\n"
                + "Date: hoy\n\nContenido";
        GmailMessageParser.Message parsed = parser.parse(Map.of("payload", Map.of("headers", List.of(
                Map.of("name", "From", "value", "soporte <soporte@gorearaucania.cl>"),
                Map.of("name", "Content-Type", "value", "text/plain")), "mimeType", "text/plain",
                "body", Map.of("data", Base64.getUrlEncoder().withoutPadding()
                        .encodeToString(body.getBytes(StandardCharsets.UTF_8))))));
        assertEquals("soporte <soporte@gorearaucania.cl>", parsed.sender());
        assertEquals("Persona Original <original@example.org>", parsed.originalSender());
    }

    @Test void fallsBackToCurrentBehaviorWhenXOriginalFromIsInvalid() {
        GmailMessageParser.Message parsed = parser.parse(Map.of("payload", Map.of("headers", List.of(
                Map.of("name", "X-Original-From", "value", "esto no es una dirección válida")))));
        assertEquals(null, parsed.originalSender());
    }

    @Test void matchesXOriginalFromHeaderNameCaseInsensitively() {
        GmailMessageParser.Message parsed = parser.parse(Map.of("payload", Map.of("headers", List.of(
                Map.of("name", "fRoM", "value", "soporte <soporte@gorearaucania.cl>"),
                Map.of("name", "x-oRiGiNaL-fRoM", "value", "Persona <persona@example.org>")))));
        assertEquals("soporte <soporte@gorearaucania.cl>", parsed.sender());
        assertEquals("persona@example.org", parsed.originalSender());
    }

    @Test void respectsPartCharsetAndIgnoresTextAttachments() {
        String attachment = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("NO ES EL CUERPO".getBytes(StandardCharsets.UTF_8));
        String latin1 = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("Café recibido".getBytes(java.nio.charset.Charset.forName("ISO-8859-1")));
        Map<String, Object> payload = Map.of("mimeType", "multipart/mixed", "parts", List.of(
                Map.of("mimeType", "text/plain", "filename", "nota.txt", "body", Map.of("data", attachment)),
                Map.of("mimeType", "text/plain", "headers", List.of(Map.of("name", "Content-Type",
                        "value", "text/plain; charset=ISO-8859-1")), "body", Map.of("data", latin1))));
        assertEquals("Café recibido", parser.parse(Map.of("payload", payload)).body());
    }

    @Test void preservesCompleteBodyAboveOneHundredThousandCharacters() {
        String body="x".repeat(100_500);
        String large = Base64.getUrlEncoder().withoutPadding().encodeToString(body.getBytes(StandardCharsets.UTF_8));
        GmailMessageParser.Message parsed = parser.parse(Map.of("payload", Map.of("mimeType", "text/plain",
                "body", Map.of("data", large))));
        assertTrue(parsed.body().length() > 100_000);
        assertEquals(body, parsed.body());
    }

    @Test void keepsOuterSenderAndSeparatesSenderFromRecognizedForwardedBlock() {
        String body = "FYI\n\n---------- Forwarded message ---------\n"
                + "From: Persona Original <original@example.org>\n"
                + "Date: Tue, 9 Dec 2026 09:00:00 -0300\n"
                + "Subject: Consulta anterior\nTo: destino@example.org\n\nTexto reenviado";
        GmailMessageParser.Message parsed = parser.parse(Map.of("payload", Map.of("headers", List.of(
                Map.of("name", "From", "value", "Remitente real <actual@example.org>"),
                Map.of("name", "Subject", "value", "Fwd: Consulta anterior"),
                Map.of("name", "Content-Type", "value", "text/plain")),
                "mimeType", "text/plain", "body", Map.of("data", Base64.getUrlEncoder().withoutPadding()
                        .encodeToString(body.getBytes(StandardCharsets.UTF_8))))));
        assertEquals("Remitente real <actual@example.org>", parsed.sender());
        assertEquals("Persona Original <original@example.org>", parsed.originalSender());
        assertEquals(body, parsed.body());
    }

    @Test void doesNotInferOriginalSenderFromQuotedConversationWithoutForwardDelimiter() {
        String body = "Hola, revisa esta conversación:\nFrom: Persona Citada <citada@example.org>\n"
                + "Date: ayer\n\nGracias";
        GmailMessageParser.Message parsed = parser.parse(Map.of("payload", Map.of("headers", List.of(
                Map.of("name", "From", "value", "Remitente real <actual@example.org>"),
                Map.of("name", "Content-Type", "value", "text/plain")),
                "mimeType", "text/plain", "body", Map.of("data", Base64.getUrlEncoder().withoutPadding()
                        .encodeToString(body.getBytes(StandardCharsets.UTF_8))))));
        assertEquals("Remitente real <actual@example.org>", parsed.sender());
        assertEquals(null, parsed.originalSender());
    }

    @Test void identifiesForwardedSenderInHtmlBlockWithoutChangingReturnedBody() {
        String html = "<div>---------- Mensaje reenviado ---------</div>"
                + "<div>From: Persona Original &lt;original@example.org&gt;</div>"
                + "<div>Date: hoy</div><div>Subject: Anterior</div><div>Contenido</div>";
        Map<String, Object> payload = Map.of("headers", List.of(
                Map.of("name", "From", "value", "Remitente real <actual@example.org>")),
                "mimeType", "text/html", "body", Map.of("data", Base64.getUrlEncoder().withoutPadding()
                        .encodeToString(html.getBytes(StandardCharsets.UTF_8))));
        GmailMessageParser.Message parsed = parser.parse(Map.of("payload", payload));
        assertEquals("Remitente real <actual@example.org>", parsed.sender());
        assertEquals("Persona Original <original@example.org>", parsed.originalSender());
        assertEquals(String.join("\n", "---------- Mensaje reenviado ---------",
                "From: Persona Original <original@example.org>", "Date: hoy", "Subject: Anterior", "Contenido"), parsed.body());
    }
}
