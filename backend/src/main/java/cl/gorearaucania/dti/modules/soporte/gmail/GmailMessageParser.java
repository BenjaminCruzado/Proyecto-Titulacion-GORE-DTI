package cl.gorearaucania.dti.modules.soporte.gmail;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import jakarta.mail.internet.MimeUtility;
import jakarta.mail.internet.ContentType;
import jakarta.mail.internet.MailDateFormat;
import org.springframework.web.util.HtmlUtils;

public class GmailMessageParser {
    private static final Pattern FORWARDED_DELIMITER = Pattern.compile(
            "(?i)^\\s*(?:-{2,}\\s*(?:Forwarded message|Mensaje reenviado)\\s*-{2,}|Begin forwarded message:)\\s*$");
    private static final Pattern FORWARDED_HEADER = Pattern.compile(
            "(?i)^\\s*(From|Date|Sent|To|Cc|Subject):\\s*(.*)$");

    public Message parse(Map<?, ?> message) {
        Map<?, ?> payload = map(message.get("payload"));
        Map<?, ?> headers = headers(payload.get("headers"));
        String body = findBody(payload, false);
        if (body == null) body = findBody(payload, true);
        if (body == null) body = "";
        Instant date = internalDate(message.get("internalDate"));
        ForwardedHeaders forwarded = forwardedHeaders(body);
        if (forwarded == null) forwarded = forwardedHeadersFromHtml(payload);
        Instant sentAt = forwarded == null
                ? parseMailDate(string(headers.get("date")))
                : parseMailDate(forwarded.date());
        String originalSender = originalAddress(string(headers.get("x-original-from")));
        if (originalSender == null && forwarded != null) originalSender = decodeHeader(forwarded.sender());
        return new Message(decodeHeader(string(headers.get("from"))),
                decodeHeader(string(headers.get("subject"))), date, sentAt, body, originalSender,
                decodeHeader(string(headers.get("to"))), decodeHeader(string(headers.get("cc"))),
                decodeHeader(string(headers.get("message-id"))));
    }

    private static Instant internalDate(Object value) {
        try {
            if (value instanceof Number number) return Instant.ofEpochMilli(number.longValue());
            if (value instanceof String text) return Instant.ofEpochMilli(Long.parseLong(text.strip()));
            return null;
        } catch (NumberFormatException | java.time.DateTimeException ignored) {
            return null;
        }
    }

    private ForwardedHeaders forwardedHeaders(String text) {
        String[] lines = text.split("\\R", -1);
        for (int marker = 0; marker < lines.length; marker++) {
            if (!FORWARDED_DELIMITER.matcher(lines[marker]).matches()) continue;
            Map<String, String> forwardedHeaders = new java.util.HashMap<>();
            int end = Math.min(lines.length, marker + 12);
            for (int i = marker + 1; i < end; i++) {
                String line = lines[i];
                if (line.isBlank()) {
                    if (!forwardedHeaders.isEmpty()) break;
                    continue;
                }
                Matcher header = FORWARDED_HEADER.matcher(line);
                if (!header.matches()) break;
                forwardedHeaders.put(header.group(1).toLowerCase(java.util.Locale.ROOT), header.group(2).trim());
            }
            String from = forwardedHeaders.get("from");
            boolean hasContextHeader = forwardedHeaders.containsKey("date") || forwardedHeaders.containsKey("sent")
                    || forwardedHeaders.containsKey("to") || forwardedHeaders.containsKey("cc")
                    || forwardedHeaders.containsKey("subject");
            if (from != null && !from.isBlank() && hasContextHeader) {
                String forwardedDate = forwardedHeaders.get("date");
                if (forwardedDate == null || forwardedDate.isBlank()) forwardedDate = forwardedHeaders.get("sent");
                return new ForwardedHeaders(from, forwardedDate);
            }
        }
        return null;
    }

    private ForwardedHeaders forwardedHeadersFromHtml(Map<?, ?> payload) {
        for (Object child : list(payload.get("parts"))) {
            ForwardedHeaders candidate = forwardedHeadersFromHtmlPart(map(child));
            if (candidate != null) return candidate;
        }
        if ("text/html".equalsIgnoreCase(string(payload.get("mimeType")))) {
            String data = string(map(payload.get("body")).get("data"));
            if (!data.isBlank()) return forwardedHeaders(htmlTextWithLines(
                    new String(Base64.getUrlDecoder().decode(data), charset(payload))));
        }
        return null;
    }

    private ForwardedHeaders forwardedHeadersFromHtmlPart(Map<?, ?> part) {
        if (isAttachment(part)) return null;
        if ("text/html".equalsIgnoreCase(string(part.get("mimeType")))) {
            String data = string(map(part.get("body")).get("data"));
            if (!data.isBlank()) return forwardedHeaders(htmlTextWithLines(
                    new String(Base64.getUrlDecoder().decode(data), charset(part))));
        }
        for (Object child : list(part.get("parts"))) {
            ForwardedHeaders candidate = forwardedHeadersFromHtmlPart(map(child));
            if (candidate != null) return candidate;
        }
        return null;
    }

    private static Instant parseMailDate(String value) {
        if (value == null || value.isBlank()) return null;
        try { return new MailDateFormat().parse(value.strip()).toInstant(); }
        catch (ParseException | RuntimeException ignored) { return null; }
    }

    private static String htmlTextWithLines(String html) {
        String text = html.replaceAll("(?is)<(script|style)[^>]*>.*?</\\1>", "")
                .replaceAll("(?i)<br\\s*/?>", "\n")
                .replaceAll("(?i)</(div|p|li|tr|h[1-6])\\s*>", "\n")
                .replaceAll("(?s)<[^>]+>", " ");
        return HtmlUtils.htmlUnescape(text).replace('\r', '\n');
    }

    private static String htmlBodyText(String html) {
        return htmlTextWithLines(html).replaceAll("\\n[ \\t]+", "\n")
                .replaceAll("[ \\t]+\\n", "\n").replaceAll("[ \\t]{2,}", " ")
                .replaceAll("\\n{3,}", "\n\n").strip();
    }

    private String findBody(Map<?, ?> part, boolean html) {
        if (isAttachment(part)) return null;
        String mime = string(part.get("mimeType"));
        if ((html ? mime.equalsIgnoreCase("text/html") : mime.equalsIgnoreCase("text/plain"))) {
            String data = string(map(part.get("body")).get("data"));
            if (!data.isBlank()) {
                String decoded = new String(Base64.getUrlDecoder().decode(data), charset(part));
                return html ? htmlBodyText(decoded) : decoded;
            }
        }
        for (Object child : list(part.get("parts"))) {
            String candidate = findBody(map(child), html);
            if (candidate != null && !candidate.isBlank()) return candidate;
        }
        return null;
    }

    private static boolean isAttachment(Map<?, ?> part) {
        if (!string(part.get("filename")).isBlank()) return true;
        for (Object item : list(part.get("headers"))) {
            Map<?, ?> header = map(item);
            if ("content-disposition".equalsIgnoreCase(string(header.get("name")))) {
                return string(header.get("value")).stripLeading().toLowerCase(java.util.Locale.ROOT).startsWith("attachment");
            }
        }
        return false;
    }

    private static Charset charset(Map<?, ?> part) {
        for (Object item : list(part.get("headers"))) {
            Map<?, ?> header = map(item);
            if (!"content-type".equalsIgnoreCase(string(header.get("name")))) continue;
            try {
                String name = new ContentType(string(header.get("value"))).getParameter("charset");
                if (name != null && !name.isBlank()) return Charset.forName(name);
            } catch (Exception ignored) { return StandardCharsets.UTF_8; }
        }
        return StandardCharsets.UTF_8;
    }

    private static Map<?, ?> headers(Object value) {
        java.util.Map<String, String> result = new java.util.HashMap<>();
        for (Object item : list(value)) {
            Map<?, ?> header = map(item);
            String name = string(header.get("name"));
            if (!name.isBlank()) result.put(name.toLowerCase(java.util.Locale.ROOT), string(header.get("value")));
        }
        return result;
    }
    private static Map<?, ?> map(Object value) { return value instanceof Map<?, ?> m ? m : Map.of(); }
    private static List<?> list(Object value) { return value instanceof List<?> l ? l : List.of(); }
    private static String string(Object value) { return value == null ? "" : value.toString(); }
    private static String decodeHeader(String value) {
        try { return MimeUtility.decodeText(value); }
        catch (Exception ignored) { return value; }
    }

    private static String originalAddress(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            InternetAddress[] addresses = InternetAddress.parse(decodeHeader(value), true);
            if (addresses.length != 1 || addresses[0].isGroup()) return null;
            addresses[0].validate();
            String address = addresses[0].getAddress();
            return address == null || address.isBlank() ? null : address;
        } catch (AddressException | RuntimeException ignored) {
            return null;
        }
    }

    private record ForwardedHeaders(String sender, String date) {}

    public record Message(String sender, String subject, Instant receivedAt, Instant sentAt, String body, String originalSender,
            String to, String cc, String rfcMessageId) {
        public Message(String sender,String subject,Instant receivedAt,String body,String originalSender) {
            this(sender,subject,receivedAt,null,body,originalSender,"","",null);
        }
    }
}
