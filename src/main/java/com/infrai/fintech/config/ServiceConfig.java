package com.infrai.fintech.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public record ServiceConfig(String baseUrl, String apiKey, String experimentKey, int port) {
    public static ServiceConfig load() throws IOException {
        Properties properties = new Properties();
        Path file = Path.of("config/application.properties");
        if (Files.exists(file)) {
            try (InputStream input = Files.newInputStream(file)) {
                properties.load(input);
            }
        }

        String apiKey = System.getenv("INFRAI_API_KEY");
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("INFRAI_API_KEY is required");
        }
        return new ServiceConfig(
                setting("INFRAI_BASE_URL", properties, "infrai.base-url", "https://api.infrai.cc"),
                apiKey,
                setting("PAYMENT_EXPERIMENT_KEY", properties, "payment.experiment-key", "payment-review-v2"),
                Integer.parseInt(setting("PORT", properties, "server.port", "8080")));
    }

    private static String setting(String environmentName, Properties properties, String propertyName, String fallback) {
        String environmentValue = System.getenv(environmentName);
        return environmentValue == null || environmentValue.isBlank()
                ? properties.getProperty(propertyName, fallback)
                : environmentValue;
    }
}
