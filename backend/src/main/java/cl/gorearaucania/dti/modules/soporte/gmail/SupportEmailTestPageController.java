package cl.gorearaucania.dti.modules.soporte.gmail;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

@Controller
@Profile("local")
public class SupportEmailTestPageController {
    private final SupportGmailProperties properties;

    public SupportEmailTestPageController(SupportGmailProperties properties) {
        this.properties = properties;
    }

    @GetMapping(value = "/dev/soporte/email-test", produces = MediaType.TEXT_HTML_VALUE)
    @ResponseBody
    @PreAuthorize("hasRole('PersonalDTI')")
    public ResponseEntity<String> emailTestPage() throws IOException {
        String html;
        try (var input = new ClassPathResource("devtools/soporte-email-test.html").getInputStream()) {
            html = StreamUtils.copyToString(input, StandardCharsets.UTF_8);
        }
        html = html.replace("__SUPPORT_GMAIL_MAILBOX__", escapeHtml(properties.mailbox()));
        return ResponseEntity.ok().contentType(new MediaType("text", "html", StandardCharsets.UTF_8))
                .cacheControl(CacheControl.noStore()).body(html);
    }

    private static String escapeHtml(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
