package com.infrai.fintech.controller;

import com.infrai.fintech.client.InfraiException;
import com.infrai.fintech.client.InfraiGateway;
import com.infrai.fintech.client.Json;
import com.infrai.fintech.config.ServiceConfig;
import com.infrai.fintech.service.PaymentExperimentService;
import com.infrai.fintech.service.PaymentExperimentService.Decision;
import com.infrai.fintech.service.PaymentExperimentService.PaymentEvent;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

public final class PaymentDecisionServer {
    private PaymentDecisionServer() {}

    public static void main(String[] args) throws IOException {
        ServiceConfig config = ServiceConfig.load();
        PaymentExperimentService service = new PaymentExperimentService(
                new InfraiGateway(config.baseUrl(), config.apiKey()), config.experimentKey());
        HttpServer server = HttpServer.create(new InetSocketAddress(config.port()), 0);
        server.createContext("/payments/evaluate", exchange -> handle(exchange, service));
        server.start();
        System.out.println("Payment decision service listening on http://localhost:" + config.port());
    }

    private static void handle(HttpExchange exchange, PaymentExperimentService service) throws IOException {
        if (!"POST".equals(exchange.getRequestMethod())) {
            write(exchange, 405, Map.of("error", "POST required"));
            return;
        }
        try {
            Map<String, Object> input = Json.object(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            Decision decision = service.evaluate(new PaymentEvent(
                    text(input, "paymentId"), text(input, "userId"),
                    ((BigDecimal) input.get("amountMinor")).longValueExact(), text(input, "currency")));
            Map<String, Object> output = new LinkedHashMap<>();
            output.put("paymentId", decision.paymentId());
            output.put("userId", decision.userId());
            output.put("variant", decision.variant());
            output.put("action", decision.action());
            output.put("reason", decision.reason());
            output.put("notification", decision.notification());
            write(exchange, 200, output);
        } catch (InfraiException exception) {
            int status = exception.status() >= 400 && exception.status() < 500 ? exception.status() : 502;
            write(exchange, status, Map.of("error", exception.code(), "message", exception.getMessage()));
        } catch (IllegalArgumentException | ArithmeticException | NullPointerException exception) {
            write(exchange, 400, Map.of("error", "INVALID_PAYMENT_EVENT", "message", exception.getMessage()));
        } catch (RuntimeException exception) {
            write(exchange, 502, Map.of("error", "DEPENDENCY_ERROR", "message", "Payment decision unavailable"));
        }
    }

    private static String text(Map<String, Object> input, String key) {
        Object value = input.get(key);
        return value == null ? null : value.toString();
    }

    private static void write(HttpExchange exchange, int status, Map<String, Object> body) throws IOException {
        byte[] bytes = Json.string(body).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
