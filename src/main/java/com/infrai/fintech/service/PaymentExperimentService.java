package com.infrai.fintech.service;

import java.util.LinkedHashMap;
import java.util.Map;

public final class PaymentExperimentService {
    public interface InfraiPort {
        Map<String, Object> getUser(String userId);
        String getPaymentVariant(String key, String userId);
    }

    public record PaymentEvent(String paymentId, String userId, long amountMinor, String currency) {}
    public record Decision(String paymentId, String userId, String variant, String action,
                           String reason, Map<String, Object> notification) {}

    private final InfraiPort infrai;
    private final String experimentKey;

    public PaymentExperimentService(InfraiPort infrai, String experimentKey) {
        this.infrai = infrai;
        this.experimentKey = experimentKey;
    }

    public Decision evaluate(PaymentEvent event) {
        require(event.paymentId(), "paymentId");
        require(event.userId(), "userId");
        require(event.currency(), "currency");
        if (event.amountMinor() <= 0) throw new IllegalArgumentException("amountMinor must be positive");

        Map<String, Object> user = infrai.getUser(event.userId());
        String resolvedUserId = (String) user.get("user_id");
        require(resolvedUserId, "auth user_id");
        String variant = infrai.getPaymentVariant(experimentKey, resolvedUserId);

        String action;
        String reason;
        if (event.amountMinor() >= 100_000) {
            action = "STEP_UP";
            reason = "HIGH_VALUE_PAYMENT";
        } else if ("review-first".equals(variant) && event.amountMinor() >= 25_000) {
            action = "REVIEW";
            reason = "EXPERIMENT_REVIEW_THRESHOLD";
        } else {
            action = "APPROVE";
            reason = "STANDARD_PAYMENT_PATH";
        }

        Map<String, Object> auditNotification = new LinkedHashMap<>();
        auditNotification.put("paymentId", event.paymentId());
        auditNotification.put("userId", resolvedUserId);
        auditNotification.put("experimentKey", experimentKey);
        auditNotification.put("variant", variant);
        auditNotification.put("action", action);
        auditNotification.put("reason", reason);
        return new Decision(event.paymentId(), resolvedUserId, variant, action, reason, auditNotification);
    }

    private static void require(String value, String field) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(field + " is required");
    }
}
