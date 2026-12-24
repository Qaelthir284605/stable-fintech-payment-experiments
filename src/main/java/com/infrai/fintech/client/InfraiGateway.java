package com.infrai.fintech.client;

import com.infrai.fintech.service.PaymentExperimentService;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

public final class InfraiGateway implements PaymentExperimentService.InfraiPort {
    private final HttpClient http = HttpClient.newHttpClient();
    private final String baseUrl;
    private final String apiKey;

    public InfraiGateway(String baseUrl, String apiKey) {
        this.baseUrl = baseUrl.replaceAll("/$", "");
        this.apiKey = apiKey;
    }

    @Override
    public Map<String, Object> getUser(String userId) {
        return get("/v1/auth/user/get/" + encode(userId));
    }

    @Override
    public String getPaymentVariant(String key, String userId) {
        Map<String, Object> data = get("/v1/flags/get_value/" + encode(key)
                + "?user_id=" + encode(userId) + "&default=" + encode("control"));
        Object variant = data.get("variant");
        Object value = data.get("value");
        return variant == null ? String.valueOf(value) : String.valueOf(map(variant).get("value"));
    }

    private Map<String, Object> get(String path) {
        for (int attempt = 0; attempt < 4; attempt++) {
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                    .header("Authorization", "Bearer " + apiKey)
                    .GET()
                    .build();
            HttpResponse<String> response;
            try {
                response = http.send(request, HttpResponse.BodyHandlers.ofString());
            } catch (IOException exception) {
                throw new IllegalStateException("Infrai transport error", exception);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Infrai request interrupted", exception);
            }

            Map<String, Object> envelope = Json.object(response.body());
            if (response.statusCode() == 429 && attempt < 3) {
                pause(retryDelay(response, attempt));
                continue;
            }
            if (!Boolean.TRUE.equals(envelope.get("ok"))) {
                Map<String, Object> error = map(envelope.get("error"));
                throw new InfraiException(
                        String.valueOf(error.get("code")),
                        String.valueOf(error.getOrDefault("message", "Request rejected")),
                        response.statusCode());
            }
            if (response.statusCode() >= 500) {
                throw new IllegalStateException("Infrai transport error");
            }
            return map(envelope.get("data"));
        }
        throw new IllegalStateException("Infrai retry budget exhausted");
    }

    private static long retryDelay(HttpResponse<?> response, int attempt) {
        return response.headers().firstValue("Retry-After")
                .map(value -> {
                    try { return Duration.ofSeconds(Long.parseLong(value)).toMillis(); }
                    catch (NumberFormatException ignored) { return 250L << attempt; }
                })
                .orElse(250L << attempt);
    }

    private static void pause(long milliseconds) {
        try {
            Thread.sleep(milliseconds);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Retry interrupted", exception);
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static Map<String, Object> map(Object value) {
        if (!(value instanceof Map<?, ?> source)) return Map.of();
        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) source;
        return result;
    }
}
