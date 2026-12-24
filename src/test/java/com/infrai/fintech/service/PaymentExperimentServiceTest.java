package com.infrai.fintech.service;

import com.infrai.fintech.client.InfraiGateway;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;

public final class PaymentExperimentServiceTest {
    public static void main(String[] args) throws Exception {
        RecordingPort port = new RecordingPort();
        PaymentExperimentService service = new PaymentExperimentService(port, "payment-review-v2");

        PaymentExperimentService.Decision highValue = service.evaluate(
                new PaymentExperimentService.PaymentEvent("pay_1042", "user_72", 125_000, "USD"));
        equal("STEP_UP", highValue.action(), "high-value action");
        equal("HIGH_VALUE_PAYMENT", highValue.reason(), "audit reason");
        equal("user_resolved", port.flagUserId, "stable flag subject");
        equal("user_resolved", highValue.userId(), "resolved decision user");
        equal("user_resolved", highValue.notification().get("userId"), "resolved audit user");
        equal("review-first", highValue.notification().get("variant"), "audit variant");

        PaymentExperimentService.Decision experimentReview = service.evaluate(
                new PaymentExperimentService.PaymentEvent("pay_1043", "user_72", 30_000, "USD"));
        equal("REVIEW", experimentReview.action(), "experiment action");
        equal("payment-review-v2", port.flagKey, "experiment key");
        gatewayVariant();
        System.out.println("PaymentExperimentServiceTest passed");
    }

    private static void gatewayVariant() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/", exchange -> {
            String data = exchange.getRequestURI().getPath().contains("/auth/")
                    ? "{\"user_id\":\"user_resolved\"}"
                    : "{\"value\":\"control\",\"variant\":{\"value\":\"review-first\",\"weight\":100}}";
            byte[] body = ("{\"ok\":true,\"data\":" + data + "}").getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            PaymentExperimentService service = new PaymentExperimentService(
                    new InfraiGateway("http://127.0.0.1:" + server.getAddress().getPort(), "test-key"),
                    "payment-review-v2");
            PaymentExperimentService.Decision decision = service.evaluate(
                    new PaymentExperimentService.PaymentEvent("pay_variant", "user_72", 30_000, "USD"));
            equal("review-first", decision.variant(), "gateway variant value");
            equal("REVIEW", decision.action(), "gateway review-first action");
        } finally {
            server.stop(0);
        }
    }

    private static void equal(Object expected, Object actual, String label) {
        if (!expected.equals(actual)) {
            throw new AssertionError(label + ": expected " + expected + ", got " + actual);
        }
    }

    private static final class RecordingPort implements PaymentExperimentService.InfraiPort {
        private String flagKey;
        private String flagUserId;

        @Override
        public Map<String, Object> getUser(String userId) {
            return Map.of("user_id", "user_resolved", "name", "Test Cardholder");
        }

        @Override
        public String getPaymentVariant(String key, String userId) {
            flagKey = key;
            flagUserId = userId;
            return "review-first";
        }
    }
}
