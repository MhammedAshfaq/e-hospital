package com.ehospital.security;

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

/**
 * Logs every HTTP request to the console with optional device headers and a redacted body preview
 * for POST/PUT/PATCH requests that have a body (JSON, form, or short text).
 */
public class HttpRequestLoggingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(HttpRequestLoggingFilter.class);

    private static final String REDACTED = "***";
    private static final int MAX_USER_AGENT_LOG_CHARS = 120;
    private static final int MAX_BODY_CACHE_BYTES = 16384;
    private static final int MAX_PLAIN_TEXT_BODY_LOG_CHARS = 2000;

    private static final Set<String> SENSITIVE_FIELD_NAMES = Set.of(
            "password",
            "passwd",
            "pwd",
            "pass",
            "token",
            "access_token",
            "refresh_token",
            "id_token",
            "auth",
            "authorization",
            "secret",
            "client_secret",
            "api_key",
            "apikey",
            "api-key",
            "credit_card",
            "cvv",
            "ssn",
            "pin",
            "fcm_token",
            "fcmToken");

    private static final String H_DEVICE_ID = "X-Device-Id";
    private static final String H_DEVICE_NAME = "X-Device-Name";
    private static final String H_USER_AGENT = "User-Agent";
    private static final String H_FCM = "X-Fcm-Token";

    private final boolean enabled;
    private final ObjectMapper objectMapper;

    public HttpRequestLoggingFilter(boolean enabled, ObjectMapper objectMapper) {
        this.enabled = enabled;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        if (!enabled) {
            filterChain.doFilter(request, response);
            return;
        }

        boolean wrapBody = shouldBufferRequestBody(request);
        HttpServletRequest requestToUse =
                wrapBody ? new ContentCachingRequestWrapper(request, MAX_BODY_CACHE_BYTES) : request;

        long startNs = System.nanoTime();
        String method = requestToUse.getMethod();
        String uri = requestToUse.getRequestURI();
        String query = requestToUse.getQueryString();
        String safeQuery = query == null ? null : sanitizeQueryString(query);
        String path = safeQuery == null ? uri : uri + "?" + safeQuery;
        String client = requestToUse.getRemoteAddr();

        try {
            filterChain.doFilter(requestToUse, response);
        } finally {
            long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
            int status = response.getStatus();
            String extras = buildExtras(requestToUse, wrapBody);
            if (extras.isEmpty()) {
                log.info("{} {} {} -> {} ({} ms)", method, path, client, status, durationMs);
            } else {
                log.info("{} {} {} -> {} ({} ms) | {}", method, path, client, status, durationMs, extras);
            }
        }
    }

    /** Buffer body for methods that commonly carry a payload (API JSON/forms). */
    private static boolean shouldBufferRequestBody(HttpServletRequest request) {
        String m = request.getMethod();
        if (!"POST".equalsIgnoreCase(m) && !"PUT".equalsIgnoreCase(m) && !"PATCH".equalsIgnoreCase(m)) {
            return false;
        }
        long len = request.getContentLengthLong();
        if (len == 0) {
            return false;
        }
        return true;
    }

    private String buildExtras(HttpServletRequest request, boolean bodyBuffered) {
        StringBuilder sb = new StringBuilder();
        String device = formatDeviceHeaders(request);
        if (!device.isEmpty()) {
            sb.append(device);
        }
        if (bodyBuffered && request instanceof ContentCachingRequestWrapper w) {
            String body = formatSafeBody(w);
            if (!body.isEmpty()) {
                if (sb.length() > 0) {
                    sb.append(' ');
                }
                sb.append(body);
            }
        }
        return sb.toString();
    }

    private String formatSafeBody(ContentCachingRequestWrapper w) {
        byte[] buf = w.getContentAsByteArray();
        if (buf.length == 0) {
            return "";
        }
        String contentType = w.getContentType();
        String ct = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);

        if (ct.contains("multipart/form-data")) {
            return "body=<multipart/form-data omitted>";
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
        return "body=<non-text content-type; " + buf.length + " bytes>";
    }

    private String formatJsonBody(byte[] buf) {
        try {
            JsonNode root = objectMapper.readTree(buf);
            JsonNode sanitized = sanitizeJsonTree(root);
            String compact = objectMapper.writeValueAsString(sanitized);
            if (compact.length() > MAX_PLAIN_TEXT_BODY_LOG_CHARS) {
                compact = compact.substring(0, MAX_PLAIN_TEXT_BODY_LOG_CHARS) + "…";
            }
            return "body=" + compact;
        } catch (Exception e) {
            return "body=<invalid json or truncated>";
        }
    }

    private JsonNode sanitizeJsonTree(JsonNode node) {
        if (node == null || node.isNull()) {
            return node;
        }
        if (node.isObject()) {
            ObjectNode in = (ObjectNode) node;
            ObjectNode out = objectMapper.createObjectNode();
            in.fieldNames().forEachRemaining(key -> {
                JsonNode val = in.get(key);
                if (isSensitiveFieldName(key)) {
                    out.set(key, TextNode.valueOf(REDACTED));
                } else {
                    out.set(key, sanitizeJsonTree(val));
                }
            });
            return out;
        }
        if (node.isArray()) {
            ArrayNode out = objectMapper.createArrayNode();
            for (JsonNode item : node) {
                out.add(sanitizeJsonTree(item));
            }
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
                if (i > 0) {
                    out.append('&');
                }
                String pair = pairs[i];
                int eq = pair.indexOf('=');
                if (eq <= 0) {
                    out.append(pair);
                    continue;
                }
                String rawKey = pair.substring(0, eq);
                String key = URLDecoder.decode(rawKey, StandardCharsets.UTF_8);
                if (isSensitiveFieldName(key)) {
                    out.append(rawKey).append('=').append(REDACTED);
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
        if (s.length() > MAX_PLAIN_TEXT_BODY_LOG_CHARS) {
            s = s.substring(0, MAX_PLAIN_TEXT_BODY_LOG_CHARS) + "…";
        }
        return "body=" + s;
    }

    private static String formatDeviceHeaders(HttpServletRequest r) {
        String did = trimToNull(r.getHeader(H_DEVICE_ID));
        String dname = trimToNull(r.getHeader(H_DEVICE_NAME));
        String ua = trimToNull(r.getHeader(H_USER_AGENT));
        String fcm = trimToNull(r.getHeader(H_FCM));
        if (did == null && dname == null && ua == null && fcm == null) {
            return "";
        }
        StringBuilder b = new StringBuilder();
        if (did != null) {
            b.append("deviceId=").append(did);
        }
        if (dname != null) {
            if (b.length() > 0) {
                b.append(' ');
            }
            b.append("deviceName=").append(dname);
        }
        if (ua != null) {
            if (b.length() > 0) {
                b.append(' ');
            }
            String u = ua.length() > MAX_USER_AGENT_LOG_CHARS
                    ? ua.substring(0, MAX_USER_AGENT_LOG_CHARS) + "…"
                    : ua;
            b.append("userAgent=").append(u);
        }
        if (fcm != null) {
            if (b.length() > 0) {
                b.append(' ');
            }
            b.append("fcmToken=").append(REDACTED);
        }
        return b.toString();
    }

    private static String trimToNull(String v) {
        if (v == null) {
            return null;
        }
        String t = v.trim();
        return t.isEmpty() ? null : t;
    }

    static boolean isSensitiveFieldName(String key) {
        if (key == null || key.isEmpty()) {
            return false;
        }
        String k = key.toLowerCase(Locale.ROOT);
        if (SENSITIVE_FIELD_NAMES.contains(k)) {
            return true;
        }
        if (k.contains("password")) {
            return true;
        }
        if (k.endsWith("_token") || k.endsWith("-token")) {
            return true;
        }
        if (k.endsWith("_secret") || k.endsWith("-secret")) {
            return true;
        }
        return false;
    }

    /** Redacts values for known sensitive query parameter names. */
    static String sanitizeQueryString(String query) {
        if (query == null || query.isEmpty()) {
            return query;
        }
        String[] pairs = query.split("&");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < pairs.length; i++) {
            if (i > 0) {
                out.append('&');
            }
            String pair = pairs[i];
            int eq = pair.indexOf('=');
            if (eq <= 0) {
                out.append(pair);
                continue;
            }
            String rawKey = pair.substring(0, eq);
            String decodedKey = decodeParamName(rawKey);
            if (isSensitiveFieldName(decodedKey)) {
                out.append(rawKey).append('=').append(REDACTED);
            } else {
                out.append(pair);
            }
        }
        return out.toString();
    }

    private static String decodeParamName(String rawKey) {
        try {
            return URLDecoder.decode(rawKey, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return rawKey;
        }
    }
}
