package com.ehospital.filter;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

import org.reactivestreams.Publisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.http.server.reactive.ServerHttpResponseDecorator;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Component
public class RequestLoggingFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(RequestLoggingFilter.class);

    private static final String REDACTED = "***";
    private static final int MAX_BODY_LOG_BYTES = 2048;
    private static final Set<HttpMethod> BODY_METHODS = Set.of(HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH);

    private static final Set<String> SENSITIVE_FIELD_NAMES = Set.of(
            "password", "passwd", "pwd", "pass", "token", "access_token",
            "refresh_token", "id_token", "auth", "authorization", "secret",
            "client_secret", "api_key", "apikey", "api-key", "credit_card",
            "cvv", "ssn", "pin", "fcm_token", "fcmToken");

    private final ObjectMapper objectMapper;

    public RequestLoggingFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String method = request.getMethod().name();
        String path = request.getURI().getRawPath();
        String query = request.getURI().getRawQuery();
        String safeQuery = query == null ? null : sanitizeQueryString(query);
        String fullPath = safeQuery == null ? path : path + "?" + safeQuery;
        String clientIp = getClientIp(request);

        long startNs = System.nanoTime();

        boolean hasBody = BODY_METHODS.contains(request.getMethod())
                && request.getHeaders().getContentLength() > 0;

        if (!hasBody) {
            ServerHttpResponse decorated = new LoggingResponseDecorator(exchange, startNs, method, fullPath, clientIp);
            return chain.filter(exchange.mutate().response(decorated).build());
        }

        return DataBufferUtils.join(request.getBody())
                .defaultIfEmpty(DefaultDataBufferFactory.sharedInstance.wrap(new byte[0]))
                .flatMap(dataBuffer -> {
                    byte[] bytes = new byte[dataBuffer.readableByteCount()];
                    dataBuffer.read(bytes);
                    DataBufferUtils.release(dataBuffer);

                    String bodyPreview = formatBody(bytes, request.getHeaders().getContentType());

                    Flux<DataBuffer> cachedBody = Flux.just(
                            DefaultDataBufferFactory.sharedInstance.wrap(bytes));
                    ServerHttpRequest mutatedRequest = new org.springframework.http.server.reactive.ServerHttpRequestDecorator(request) {
                        @Override
                        public Flux<DataBuffer> getBody() {
                            return cachedBody;
                        }
                    };

                    ServerHttpResponse decorated = new LoggingResponseDecorator(
                            exchange, startNs, method, fullPath, clientIp, bodyPreview);

                    return chain.filter(exchange.mutate()
                            .request(mutatedRequest)
                            .response(decorated)
                            .build());
                });
    }

    private String formatBody(byte[] bytes, MediaType contentType) {
        if (bytes.length == 0) {
            return "";
        }
        if (contentType != null) {
            String ct = contentType.toString().toLowerCase(Locale.ROOT);
            if (ct.contains("multipart/form-data")) {
                return "body=<multipart omitted>";
            }
            if (ct.contains("application/json") || ct.contains("+json")) {
                return formatJsonBody(bytes);
            }
            if (ct.contains("application/x-www-form-urlencoded")) {
                return formatFormBody(bytes);
            }
        }
        String body = new String(bytes, StandardCharsets.UTF_8);
        if (body.length() > MAX_BODY_LOG_BYTES) {
            body = body.substring(0, MAX_BODY_LOG_BYTES) + "…";
        }
        return "body=" + body;
    }

    private String formatJsonBody(byte[] bytes) {
        try {
            JsonNode root = objectMapper.readTree(bytes);
            JsonNode sanitized = sanitizeJsonTree(root);
            String compact = objectMapper.writeValueAsString(sanitized);
            if (compact.length() > MAX_BODY_LOG_BYTES) {
                compact = compact.substring(0, MAX_BODY_LOG_BYTES) + "…";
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

    private String formatFormBody(byte[] bytes) {
        try {
            String raw = new String(bytes, StandardCharsets.UTF_8);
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

    private static String getClientIp(ServerHttpRequest request) {
        String ip = request.getHeaders().getFirst("X-Forwarded-For");
        if (ip != null && !ip.isBlank()) {
            return ip.split(",")[0].trim();
        }
        ip = request.getHeaders().getFirst("X-Real-IP");
        if (ip != null && !ip.isBlank()) {
            return ip.trim();
        }
        return request.getRemoteAddress() != null
                ? request.getRemoteAddress().getAddress().getHostAddress()
                : "-";
    }

    private static class LoggingResponseDecorator extends ServerHttpResponseDecorator {

        private final long startNs;
        private final String method;
        private final String path;
        private final String clientIp;
        private final String bodyPreview;

        LoggingResponseDecorator(ServerWebExchange exchange, long startNs,
                String method, String path, String clientIp) {
            this(exchange, startNs, method, path, clientIp, "");
        }

        LoggingResponseDecorator(ServerWebExchange exchange, long startNs,
                String method, String path, String clientIp, String bodyPreview) {
            super(exchange.getResponse());
            this.startNs = startNs;
            this.method = method;
            this.path = path;
            this.clientIp = clientIp;
            this.bodyPreview = bodyPreview;
        }

        @Override
        public Mono<Void> writeWith(Publisher<? extends DataBuffer> body) {
            long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
            HttpStatus status = getStatusCode() instanceof HttpStatus s ? s : HttpStatus.resolve(getStatusCode().value());

            if (bodyPreview.isEmpty()) {
                log.info("{} {} {} -> {} ({} ms)", method, path, clientIp,
                        status != null ? status.value() : getStatusCode().value(), durationMs);
            } else {
                log.info("{} {} {} -> {} ({} ms) | {}", method, path, clientIp,
                        status != null ? status.value() : getStatusCode().value(), durationMs, bodyPreview);
            }
            return super.writeWith(body);
        }
    }
}
