package com.ehospital.filter;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

public class RequestLoggingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RequestLoggingFilter.class);

    private static final String REDACTED = "***";
    private static final int MAX_BODY_CACHE_BYTES = 16384;
    private static final int MAX_BODY_LOG_CHARS = 2000;

    private static final Set<String> SENSITIVE_FIELD_NAMES = Set.of(
            "password", "passwd", "pwd", "pass", "token", "access_token",
            "refresh_token", "id_token", "auth", "authorization", "secret",
            "client_secret", "api_key", "apikey", "api-key", "credit_card",
            "cvv", "ssn", "pin");

    private final ObjectMapper objectMapper;

    public RequestLoggingFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        boolean wrapBody = shouldBufferBody(request);
        HttpServletRequest requestToUse = wrapBody
                ? new ContentCachingRequestWrapper(request, MAX_BODY_CACHE_BYTES)
                : request;

        long startNs = System.nanoTime();
        String method = requestToUse.getMethod();
        String uri = requestToUse.getRequestURI();
        String query = requestToUse.getQueryString();
        String safeQuery = query == null ? null : sanitizeQueryString(query);
        String path = safeQuery == null ? uri : uri + "?" + safeQuery;
        String clientIp = getClientIp(requestToUse);

        try {
            filterChain.doFilter(requestToUse, response);
        } finally {
            long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
            int status = response.getStatus();
            String bodyPreview = wrapBody ? formatBody((ContentCachingRequestWrapper) requestToUse) : "";

            if (bodyPreview.isEmpty()) {
                log.info("{} {} {} -> {} ({} ms)", method, path, clientIp, status, durationMs);
            } else {
                log.info("{} {} {} -> {} ({} ms) | {}", method, path, clientIp, status, durationMs, bodyPreview);
            }
        }
    }

    private static boolean shouldBufferBody(HttpServletRequest request) {
        String m = request.getMethod();
        if (!"POST".equalsIgnoreCase(m) && !"PUT".equalsIgnoreCase(m) && !"PATCH".equalsIgnoreCase(m)) {
            return false;
        }
        return request.getContentLengthLong() != 0;
    }

    private String formatBody(ContentCachingRequestWrapper w) {
        byte[] buf = w.getContentAsByteArray();
        if (buf.length == 0) {
            return "";
        }
        String contentType = w.getContentType();
        String ct = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);

        if (ct.contains("multipart/form-data")) {
            return "body=<multipart omitted>";
        }
        if (ct.contains("application/json") || ct.contains("+json")) {
            return formatJsonBody(buf);
        }
        if (ct.contains("application/x-www-form-urlencoded")) {
            return formatFormBody(buf);
        }
        if (ct.startsWith("text/") || ct.isEmpty()) {
            return formatPlainTextBody(buf);
        }
        return "body=<non-text content; " + buf.length + " bytes>";
    }

    private String formatJsonBody(byte[] buf) {
        try {
            JsonNode root = objectMapper.readTree(buf);
            JsonNode sanitized = sanitizeJsonTree(root);
            String compact = objectMapper.writeValueAsString(sanitized);
            if (compact.length() > MAX_BODY_LOG_CHARS) {
                compact = compact.substring(0, MAX_BODY_LOG_CHARS) + "…";
            }
            return "body=" + compact;
        } catch (Exception e) {
            return "body=<invalid json>";
        }
    }

    private JsonNode sanitizeJsonTree(JsonNode node) {
        if (node == null || node.isNull()) return node;
        if (node.isObject()) {
            ObjectNode in = (ObjectNode) node;
            ObjectNode out = objectMapper.createObjectNode();
            in.fieldNames().forEachRemaining(key -> {
                if (isSensitiveFieldName(key)) {
                    out.set(key, TextNode.valueOf(REDACTED));
                } else {
                    out.set(key, sanitizeJsonTree(in.get(key)));
                }
            });
            return out;
        }
        if (node.isArray()) {
            ArrayNode out = objectMapper.createArrayNode();
            for (JsonNode item : node) out.add(sanitizeJsonTree(item));
            return out;
        }
        return node;
    }

    private String formatFormBody(byte[] buf) {
        try {
            String raw = new String(buf, StandardCharsets.UTF_8);
            String[] pairs = raw.split("&");
            StringBuilder out = new StringBuilder("body=");
            for (int i = 0; i < pairs.length; i++) {
                if (i > 0) out.append('&');
                String pair = pairs[i];
                int eq = pair.indexOf('=');
                if (eq <= 0) { out.append(pair); continue; }
                String key = URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8);
                if (isSensitiveFieldName(key)) {
                    out.append(pair.substring(0, eq)).append('=').append(REDACTED);
                } else {
                    out.append(pair);
                }
            }
            return out.toString();
        } catch (Exception e) {
            return "body=<unparsed form>";
        }
    }

    private String formatPlainTextBody(byte[] buf) {
        String s = new String(buf, StandardCharsets.UTF_8);
        if (s.length() > MAX_BODY_LOG_CHARS) {
            s = s.substring(0, MAX_BODY_LOG_CHARS) + "…";
        }
        return "body=" + s;
    }

    private static String getClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip != null && !ip.isBlank()) return ip.split(",")[0].trim();
        ip = request.getHeader("X-Real-IP");
        if (ip != null && !ip.isBlank()) return ip.trim();
        return request.getRemoteAddr();
    }

    static boolean isSensitiveFieldName(String key) {
        if (key == null || key.isEmpty()) return false;
        String k = key.toLowerCase(Locale.ROOT);
        if (SENSITIVE_FIELD_NAMES.contains(k)) return true;
        if (k.contains("password")) return true;
        if (k.endsWith("_token") || k.endsWith("-token")) return true;
        if (k.endsWith("_secret") || k.endsWith("-secret")) return true;
        return false;
    }

    static String sanitizeQueryString(String query) {
        if (query == null || query.isEmpty()) return query;
        String[] pairs = query.split("&");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < pairs.length; i++) {
            if (i > 0) out.append('&');
            String pair = pairs[i];
            int eq = pair.indexOf('=');
            if (eq <= 0) { out.append(pair); continue; }
            String rawKey = pair.substring(0, eq);
            try {
                String decodedKey = URLDecoder.decode(rawKey, StandardCharsets.UTF_8);
                if (isSensitiveFieldName(decodedKey)) {
                    out.append(rawKey).append('=').append(REDACTED);
                    continue;
                }
            } catch (Exception ignored) {}
            out.append(pair);
        }
        return out.toString();
    }
}
