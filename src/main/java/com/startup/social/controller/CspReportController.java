package com.startup.social.controller;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.startup.social.security.ClientIpResolver;
import com.startup.social.security.LoginRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Tarayicinin CSP ihlal raporlari (Content-Security-Policy "report-uri" ve "report-to").
 * Herkese acik oldugu icin: govde 16 KB ile sinirli, IP basina dakikalik sinir var, alanlar kisaltilip
 * satir sonlari temizlenerek loglanir (log enjeksiyonu yok), adreslerin sorgu kismi (token vb.) atilir.
 * Her zaman 204 doner; saldirgan bu uctan bilgi alamaz.
 */
@RestController
@RequestMapping("/api/security")
public class CspReportController {

    private static final Logger log = LoggerFactory.getLogger("security.csp");
    private static final int MAX_BODY_BYTES = 16 * 1024;
    private static final int MAX_REPORTS_PER_WINDOW = 30;
    private static final int MAX_REPORTS_PER_REQUEST = 10;

    private final ObjectMapper objectMapper;
    private final ClientIpResolver clientIpResolver;
    private final LoginRateLimiter limiter;

    public CspReportController(ObjectMapper objectMapper, ClientIpResolver clientIpResolver, LoginRateLimiter limiter) {
        this.objectMapper = objectMapper;
        this.clientIpResolver = clientIpResolver;
        this.limiter = limiter;
    }

    @PostMapping("/csp-report")
    public ResponseEntity<Void> report(HttpServletRequest request) {
        String ip = clientIpResolver.resolve(request);
        String key = "csp:" + ip;
        if (limiter.isBlocked(key, MAX_REPORTS_PER_WINDOW)) {
            return ResponseEntity.noContent().build();
        }
        limiter.recordFailure(key);
        try {
            JsonNode root = objectMapper.readTree(readLimited(request.getInputStream()));
            if (root == null) {
                return ResponseEntity.noContent().build();
            }
            if (root.isArray()) {
                // report-to (Reporting API): [{type:"csp-violation", url, body:{...}}]
                int n = 0;
                for (JsonNode item : root) {
                    if (n++ >= MAX_REPORTS_PER_REQUEST) break;
                    if ("csp-violation".equals(item.path("type").asString())) {
                        JsonNode b = item.path("body");
                        logViolation(ip, b.path("documentURL").asString(item.path("url").asString()), b.path("effectiveDirective").asString(),
                                b.path("blockedURL").asString(), b.path("sourceFile").asString(), b.path("lineNumber").asString(),
                                b.path("disposition").asString());
                    }
                }
            } else {
                // report-uri: {"csp-report": {...}}
                JsonNode r = root.path("csp-report");
                if (!r.isMissingNode()) {
                    logViolation(ip, r.path("document-uri").asString(), r.path("effective-directive").asString(r.path("violated-directive").asString()),
                            r.path("blocked-uri").asString(), r.path("source-file").asString(), r.path("line-number").asString(),
                            r.path("disposition").asString());
                }
            }
        } catch (IOException | RuntimeException e) {
            log.debug("Okunamayan CSP raporu ip={}", ip);
        }
        return ResponseEntity.noContent().build();
    }

    private void logViolation(String ip, String page, String directive, String blocked, String source, String line, String disposition) {
        log.warn("CSP ihlali: yonerge={} engellenen={} sayfa={} kaynak={}:{} mod={} ip={}",
                clean(directive, 60), cleanUrl(blocked), cleanUrl(page), cleanUrl(source), clean(line, 10),
                clean(disposition.isEmpty() ? "enforce" : disposition, 10), ip);
    }

    private static byte[] readLimited(InputStream in) throws IOException {
        byte[] data = in.readNBytes(MAX_BODY_BYTES + 1);
        if (data.length > MAX_BODY_BYTES) {
            throw new IOException("CSP raporu cok buyuk");
        }
        return data;
    }

    /** Sorgu ve parca kismini at (token/kisisel veri loga girmesin), kisalt. */
    static String cleanUrl(String url) {
        if (url == null) return "";
        int cut = url.length();
        for (char c : new char[]{'?', '#'}) {
            int i = url.indexOf(c);
            if (i >= 0 && i < cut) cut = i;
        }
        return clean(url.substring(0, cut), 200);
    }

    static String clean(String value, int max) {
        if (value == null) return "";
        String v = value.replaceAll("[\\r\\n\\t\\p{Cntrl}]", " ").trim();
        byte[] bytes = v.getBytes(StandardCharsets.UTF_8);
        return bytes.length <= max ? v : v.substring(0, Math.min(v.length(), max)) + "…";
    }
}
