package com.ams.service;

import com.ams.model.Webhook;
import com.ams.model.WebhookEvent;
import com.ams.repository.WebhookEventRepository;
import com.ams.repository.WebhookRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class WebhookService {

    private final WebhookRepository webhookRepo;
    private final WebhookEventRepository eventRepo;
    private final SettingService settings;
    private final ObjectMapper mapper;

    @Transactional
    public void broadcastUserChange(String eventType, Map<String, Object> user, List<String> trace) {
        List<String> normalizedTrace = normalizeTrace(trace);
        List<Webhook> webhooks = webhookRepo.findActiveOutbound().stream()
                .filter(w -> matchesEvent(w, eventType)).toList();
        if (webhooks.isEmpty()) return;

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("event", eventType);
        payload.put("entity", "user");
        payload.put("entity_id", user.get("id"));
        payload.put("origin_app", settings.get("app_name", "AMS"));
        payload.put("trace", normalizedTrace);
        payload.put("sent_at", LocalDateTime.now().toString());
        payload.put("data", Map.of("user", user));

        for (Webhook w : webhooks) {
            WebhookEvent e = new WebhookEvent();
            e.setWebhookId(w.getId());
            e.setEventType(eventType);
            e.setEntityType("user");
            e.setEntityId(String.valueOf(user.get("id")));
            try {
                e.setPayload(mapper.writeValueAsString(payload));
                e.setTracePath(mapper.writeValueAsString(normalizedTrace));
            } catch (Exception ex) { e.setPayload("{}"); e.setTracePath("[]"); }
            eventRepo.save(e);
        }
        processPending(Math.min(10, webhooks.size()));
    }

    @Transactional
    public Map<String, Integer> processPending(int limit) {
        List<WebhookEvent> pending = eventRepo.findPending(LocalDateTime.now(), limit);
        int success = 0, failed = 0;
        for (WebhookEvent e : pending) {
            Optional<Webhook> wOpt = webhookRepo.findById(e.getWebhookId());
            if (wOpt.isEmpty()) {
                markFailure(e, "Webhook no longer exists.", null);
                failed++;
                continue;
            }
            Webhook w = wOpt.get();
            try {
                Map<String, Object> payloadMap = mapper.readValue(e.getPayload(), Map.class);
                DeliveryResult r = deliver(w, payloadMap);
                if (r.status() >= 200 && r.status() < 300) {
                    e.setStatus("completed");
                    e.setAttempts(e.getAttempts() + 1);
                    e.setResponseCode(r.status());
                    e.setLastError(null);
                    e.setNextAttemptAt(null);
                    eventRepo.save(e);
                    w.setLastResponseCode(r.status());
                    w.setLastTriggeredAt(LocalDateTime.now());
                    webhookRepo.save(w);
                    success++;
                } else {
                    markFailure(e, "HTTP " + r.status(), r.status());
                    failed++;
                }
            } catch (Exception ex) {
                markFailure(e, ex.getMessage(), null);
                failed++;
            }
        }
        return Map.of("success", success, "failed", failed);
    }

    public long countActiveOutbound() { return webhookRepo.countActiveOutbound(); }

    public boolean verifyInboundSignature(String body, String signature) {
        String secret = settings.get("inbound_webhook_secret", "");
        if (secret.isBlank() || signature == null || signature.isBlank()) return false;
        String expected = "sha256=" + hmacSha256(body, secret);
        return java.security.MessageDigest.isEqual(expected.getBytes(), signature.trim().getBytes());
    }

    public boolean traceAlreadyVisited(List<String> trace) {
        String key = settings.get("app_key", "local-app");
        return trace != null && trace.contains(key);
    }

    private void markFailure(WebhookEvent e, String error, Integer code) {
        int attempts = e.getAttempts() + 1;
        String status = attempts >= 5 ? "failed" : "retry";
        int minutes = Math.min(30, Math.max(1, (int) Math.pow(2, attempts - 1)));
        e.setStatus(status);
        e.setAttempts(attempts);
        e.setLastError(error);
        e.setResponseCode(code);
        e.setNextAttemptAt(status.equals("retry") ? LocalDateTime.now().plusMinutes(minutes) : null);
        eventRepo.save(e);
    }

    private DeliveryResult deliver(Webhook w, Map<String, Object> payload) {
        try {
            String body = mapper.writeValueAsString(payload);
            String event = String.valueOf(payload.getOrDefault("event", ""));
            String delivery = UUID.randomUUID().toString().replace("-", "").substring(0, 24);

            HttpRequest.Builder req = HttpRequest.newBuilder()
                    .uri(URI.create(w.getEndpointUrl()))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .header("X-AMS-Event", event)
                    .header("X-AMS-Delivery", delivery)
                    .POST(HttpRequest.BodyPublishers.ofString(body));

            if (w.getSharedSecret() != null && !w.getSharedSecret().isBlank()) {
                req.header("X-AMS-Signature", "sha256=" + hmacSha256(body, w.getSharedSecret()));
            }

            HttpResponse<String> resp = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5)).build()
                    .send(req.build(), HttpResponse.BodyHandlers.ofString());
            return new DeliveryResult(resp.statusCode());
        } catch (Exception e) {
            return new DeliveryResult(0);
        }
    }

    private boolean matchesEvent(Webhook w, String eventType) {
        String[] events = w.getEvents().split(",");
        for (String ev : events) {
            String t = ev.trim();
            if (t.equals("*") || t.equals(eventType)) return true;
        }
        return false;
    }

    private List<String> normalizeTrace(List<String> trace) {
        List<String> result = new ArrayList<>(trace != null ? trace : List.of());
        String key = settings.get("app_key", "local-app");
        if (!result.contains(key)) result.add(key);
        return result.stream().distinct().toList();
    }

    private String hmacSha256(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes()));
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    private record DeliveryResult(int status) {}
}
