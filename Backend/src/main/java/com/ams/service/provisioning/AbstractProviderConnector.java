package com.ams.service.provisioning;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

public abstract class AbstractProviderConnector implements ProviderConnector {

    protected static final ObjectMapper MAPPER = new ObjectMapper();
    protected static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8)).build();

    protected Map<String, Object> get(String url, Map<String, String> headers) throws Exception {
        HttpRequest.Builder req = HttpRequest.newBuilder().uri(URI.create(url)).GET().timeout(Duration.ofSeconds(12));
        headers.forEach(req::header);
        HttpResponse<String> resp = HTTP.send(req.build(), HttpResponse.BodyHandlers.ofString());
        return Map.of("status", resp.statusCode(), "body", resp.body());
    }

    protected Map<String, Object> post(String url, Object body, Map<String, String> headers) throws Exception {
        String json = MAPPER.writeValueAsString(body);
        HttpRequest.Builder req = HttpRequest.newBuilder().uri(URI.create(url))
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(12));
        headers.forEach(req::header);
        HttpResponse<String> resp = HTTP.send(req.build(), HttpResponse.BodyHandlers.ofString());
        return Map.of("status", resp.statusCode(), "body", resp.body());
    }

    protected Map<String, Object> postForm(String url, Map<String, String> form, Map<String, String> headers) throws Exception {
        StringBuilder sb = new StringBuilder();
        form.forEach((k, v) -> {
            if (!sb.isEmpty()) sb.append("&");
            sb.append(URLEncoder.encode(k, StandardCharsets.UTF_8)).append("=").append(URLEncoder.encode(v, StandardCharsets.UTF_8));
        });
        HttpRequest.Builder req = HttpRequest.newBuilder().uri(URI.create(url))
                .POST(HttpRequest.BodyPublishers.ofString(sb.toString()))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .timeout(Duration.ofSeconds(12));
        headers.forEach(req::header);
        HttpResponse<String> resp = HTTP.send(req.build(), HttpResponse.BodyHandlers.ofString());
        return Map.of("status", resp.statusCode(), "body", resp.body());
    }

    protected Map<String, Object> patch(String url, Object body, Map<String, String> headers) throws Exception {
        String json = MAPPER.writeValueAsString(body);
        HttpRequest.Builder req = HttpRequest.newBuilder().uri(URI.create(url))
                .method("PATCH", HttpRequest.BodyPublishers.ofString(json))
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(12));
        headers.forEach(req::header);
        HttpResponse<String> resp = HTTP.send(req.build(), HttpResponse.BodyHandlers.ofString());
        return Map.of("status", resp.statusCode(), "body", resp.body());
    }

    protected Map<String, Object> put(String url, Object body, Map<String, String> headers) throws Exception {
        String json = MAPPER.writeValueAsString(body);
        HttpRequest.Builder req = HttpRequest.newBuilder().uri(URI.create(url))
                .PUT(HttpRequest.BodyPublishers.ofString(json))
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(12));
        headers.forEach(req::header);
        HttpResponse<String> resp = HTTP.send(req.build(), HttpResponse.BodyHandlers.ofString());
        return Map.of("status", resp.statusCode(), "body", resp.body());
    }

    protected Map<String, Object> delete(String url, Map<String, String> headers) throws Exception {
        HttpRequest.Builder req = HttpRequest.newBuilder().uri(URI.create(url))
                .DELETE().timeout(Duration.ofSeconds(12));
        headers.forEach(req::header);
        HttpResponse<String> resp = HTTP.send(req.build(), HttpResponse.BodyHandlers.ofString());
        return Map.of("status", resp.statusCode(), "body", resp.body());
    }

    protected Map<String, Object> parseBody(Map<String, Object> response) {
        try {
            String body = (String) response.get("body");
            if (body == null || body.isBlank()) return Map.of();
            return MAPPER.readValue(body, Map.class);
        } catch (Exception e) { return Map.of(); }
    }

    protected Map<String, Object> assertStatus(Map<String, Object> response, List<Integer> expected, String fallback) {
        int status = (int) response.get("status");
        if (expected.contains(status)) return parseBody(response);
        Map<String, Object> body = parseBody(response);
        String msg = extractMessage(body, fallback);
        throw new RuntimeException(msg);
    }

    protected String extractMessage(Map<String, Object> body, String fallback) {
        for (String key : List.of("message", "error_description", "error")) {
            Object v = body.get(key);
            if (v instanceof String s && !s.isBlank()) return s;
            if (v instanceof Map<?,?> m) {
                Object mv = m.get("message");
                if (mv instanceof String s && !s.isBlank()) return s;
            }
        }
        return fallback;
    }

    protected String[] splitName(String fullName) {
        if (fullName == null || fullName.isBlank()) return new String[]{"User", "Account"};
        String[] parts = fullName.trim().split("\\s+", 2);
        return parts.length == 2 ? parts : new String[]{parts[0], "Account"};
    }

    protected boolean isSuspended(Map<String, Object> user) {
        String status = String.valueOf(user.getOrDefault("status", "active")).toLowerCase();
        return status.equals("inactive") || status.equals("suspended");
    }

    protected String remoteIdentifier(Map<String, Object> user, Map<String, Object> link) {
        if (link != null) {
            String rid = (String) link.get("remoteId");
            if (rid != null && !rid.isBlank()) return rid;
        }
        String email = (String) user.get("email");
        if (email != null && !email.isBlank()) return email;
        throw new RuntimeException("No remote identifier available for this user.");
    }

    protected String str(Map<String, ?> m, String key) {
        Object v = m.get(key);
        return v == null ? "" : v.toString().trim();
    }

    protected boolean bool(Map<String, String> config, String key, boolean def) {
        String v = config.getOrDefault(key, "");
        if (v.isBlank()) return def;
        return List.of("1", "true", "yes", "on").contains(v.toLowerCase());
    }

    protected String generatePassword(Map<String, String> config, String email) {
        String pw = config.getOrDefault("defaultPassword", "");
        if (!pw.isBlank()) {
            String local = email.contains("@") ? email.substring(0, email.indexOf('@')) : "user";
            return pw.replace("{email_local}", local);
        }
        return "Ams!" + Integer.toHexString(email.hashCode() ^ (int) System.currentTimeMillis()).substring(0, 8) + "Xx9";
    }

    protected String trimBody(String body) {
        if (body == null) return null;
        return body.length() > 12000 ? body.substring(0, 12000) : body;
    }

    protected String encode(String v) {
        return URLEncoder.encode(v, StandardCharsets.UTF_8);
    }
}
