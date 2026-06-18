package com.ams.controller.api;

import com.ams.model.User;
import com.ams.security.Role;
import com.ams.service.*;
import com.ams.service.provisioning.ProvisioningService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ApiController {

    private final UserService userService;
    private final ApiTokenService apiTokenService;
    private final WebhookService webhookService;
    private final ProvisioningService provisioningService;
    private final SettingService settingService;

    // ── Users ──────────────────────────────────────────────────────────────

    @GetMapping("/users")
    public ResponseEntity<?> listUsers(@RequestParam(required = false) String q, HttpServletRequest req) {
        if (!authenticate(req)) return unauthorized();
        List<Map<String, Object>> users = userService.all(q).stream().map(userService::sanitize).toList();
        return ResponseEntity.ok(Map.of("data", users));
    }

    @PostMapping("/users")
    public ResponseEntity<?> createUser(@RequestBody Map<String, Object> body, HttpServletRequest req) {
        if (!authenticate(req)) return unauthorized();
        String email = normalize(str(body, "organization_email", str(body, "email", "")));
        if (!validEmail(email)) return ResponseEntity.status(422).body(Map.of("message", "A valid organization email is required."));
        if (userService.findByEmail(email).isPresent()) return ResponseEntity.status(409).body(Map.of("message", "Organization email already exists."));

        String password = str(body, "password", "");
        if (password.length() < 10) return ResponseEntity.status(422).body(Map.of("message", "Password must be at least 10 characters."));
        String role = str(body, "role", "user");
        if (!Role.valid(role)) return ResponseEntity.status(422).body(Map.of("message", "Invalid role."));

        Map<String, Object> data = buildUserData(body, null, true);
        User u = userService.create(data);
        Map<String, Object> sanitized = userService.sanitize(u);
        webhookService.broadcastUserChange("user.created", sanitized, List.of());
        provisioningService.queueLifecycleSync("user.created", sanitized, null);
        return ResponseEntity.status(201).body(Map.of("data", sanitized));
    }

    @GetMapping("/users/{id}")
    public ResponseEntity<?> getUser(@PathVariable Long id, HttpServletRequest req) {
        if (!authenticate(req)) return unauthorized();
        return userService.findById(id)
                .map(u -> ResponseEntity.ok(Map.of("data", userService.sanitize(u))))
                .orElse(ResponseEntity.status(404).body(Map.of("message", "User not found.")));
    }

    @PutMapping("/users/{id}")
    public ResponseEntity<?> updateUser(@PathVariable Long id, @RequestBody Map<String, Object> body, HttpServletRequest req) {
        if (!authenticate(req)) return unauthorized();
        Optional<User> existing = userService.findById(id);
        if (existing.isEmpty()) return ResponseEntity.status(404).body(Map.of("message", "User not found."));

        Map<String, Object> prev = userService.sanitize(existing.get());
        Map<String, Object> data = buildUserData(body, existing.get(), false);
        User u = userService.update(id, data);
        Map<String, Object> sanitized = userService.sanitize(u);
        webhookService.broadcastUserChange("user.updated", sanitized, List.of());
        provisioningService.queueLifecycleSync("user.updated", sanitized, prev);
        return ResponseEntity.ok(Map.of("data", sanitized));
    }

    @DeleteMapping("/users/{id}")
    public ResponseEntity<?> deleteUser(@PathVariable Long id, HttpServletRequest req) {
        if (!authenticate(req)) return unauthorized();
        Optional<User> u = userService.findById(id);
        if (u.isEmpty()) return ResponseEntity.status(404).body(Map.of("message", "User not found."));
        Map<String, Object> sanitized = userService.sanitize(u.get());
        userService.delete(id);
        webhookService.broadcastUserChange("user.deleted", sanitized, List.of());
        provisioningService.queueLifecycleSync("user.deleted", sanitized, null);
        return ResponseEntity.ok(Map.of("message", "User deleted."));
    }

    // ── Inbound Webhook ────────────────────────────────────────────────────

    @PostMapping("/webhooks/inbound")
    public ResponseEntity<?> inbound(@RequestBody String rawBody,
                                      @RequestHeader(value = "X-AMS-Signature", required = false) String sig,
                                      HttpServletRequest req) {
        if (!webhookService.verifyInboundSignature(rawBody, sig))
            return ResponseEntity.status(401).body(Map.of("message", "Invalid webhook signature."));

        Map<String, Object> payload;
        try { payload = new com.fasterxml.jackson.databind.ObjectMapper().readValue(rawBody, Map.class); }
        catch (Exception e) { return ResponseEntity.status(422).body(Map.of("message", "Invalid JSON payload.")); }

        List<String> trace = payload.get("trace") instanceof List<?> l ? l.stream().map(Object::toString).toList() : List.of();
        if (webhookService.traceAlreadyVisited(trace)) return ResponseEntity.status(202).body(Map.of("message", "Trace already processed here."));

        String event = str(payload, "event", "");
        Map<String, Object> data = payload.get("data") instanceof Map<?,?> m ? (Map<String, Object>) m : Map.of();
        Map<String, Object> userPayload = data.get("user") instanceof Map<?,?> u ? (Map<String, Object>) u : Map.of();

        if (event.isBlank() || userPayload.isEmpty()) return ResponseEntity.status(422).body(Map.of("message", "Missing event or user data."));

        if ("user.deleted".equals(event)) {
            handleDeleteInbound(userPayload);
        } else {
            Map<String, Object> upsertData = new HashMap<>();
            upsertData.put("externalId", str(userPayload, "external_id", null));
            upsertData.put("employeeId", str(userPayload, "employee_id", null));
            upsertData.put("fullName", str(userPayload, "full_name", "Unknown User"));
            upsertData.put("email", str(userPayload, "organization_email", str(userPayload, "email", "")));
            upsertData.put("personalEmail", str(userPayload, "personal_email", null));
            upsertData.put("phone", str(userPayload, "phone", null));
            upsertData.put("department", str(userPayload, "department", null));
            upsertData.put("title", str(userPayload, "title", null));
            upsertData.put("role", str(userPayload, "role", "user"));
            upsertData.put("status", str(userPayload, "status", "active"));
            upsertData.put("source", "webhook");
            User u = userService.upsertByExternal(upsertData);
            if (u != null) webhookService.broadcastUserChange(event, userService.sanitize(u), trace);
        }

        return ResponseEntity.status(202).body(Map.of("message", "Webhook processed."));
    }

    // ── Helpers ────────────────────────────────────────────────────────────

    private boolean authenticate(HttpServletRequest req) {
        String token = bearerToken(req);
        if (token == null || token.isBlank()) return false;
        return apiTokenService.findByToken(token).isPresent();
    }

    private String bearerToken(HttpServletRequest req) {
        String auth = req.getHeader("Authorization");
        if (auth != null && auth.startsWith("Bearer ")) return auth.substring(7).trim();
        String key = req.getHeader("X-API-Key");
        return key != null ? key.trim() : null;
    }

    private ResponseEntity<Map<String, String>> unauthorized() {
        return ResponseEntity.status(401).body(Map.of("message", "Missing or invalid API token."));
    }

    private void handleDeleteInbound(Map<String, Object> userPayload) {
        String extId = str(userPayload, "external_id", null);
        String email = str(userPayload, "organization_email", str(userPayload, "email", null));
        Optional<User> u = Optional.empty();
        if (extId != null) u = userService.findByExternalId(extId);
        if (u.isEmpty() && email != null) u = userService.findByEmail(email);
        u.ifPresent(user -> userService.delete(user.getId()));
    }

    private Map<String, Object> buildUserData(Map<String, Object> body, User existing, boolean creating) {
        Map<String, Object> m = new HashMap<>();
        m.put("externalId", body.getOrDefault("external_id", existing != null ? existing.getExternalId() : null));
        m.put("employeeId", body.getOrDefault("employee_id", existing != null ? existing.getEmployeeId() : null));
        m.put("fullName", str(body, "full_name", str(body, "name", existing != null ? existing.getFullName() : "")));
        m.put("email", normalize(str(body, "organization_email", str(body, "email", existing != null ? existing.getEmail() : ""))));
        m.put("personalEmail", str(body, "personal_email", existing != null ? existing.getPersonalEmail() : null));
        m.put("phone", str(body, "phone", existing != null ? existing.getPhone() : null));
        m.put("department", str(body, "department", existing != null ? existing.getDepartment() : null));
        m.put("title", str(body, "title", existing != null ? existing.getTitle() : null));
        m.put("role", str(body, "role", existing != null ? existing.getRole() : "user"));
        m.put("status", str(body, "status", existing != null ? existing.getStatus() : "active"));
        String pw = str(body, "password", "");
        if (!pw.isBlank()) m.put("password", pw);
        return m;
    }

    private String str(Map<String, ?> m, String key, Object def) {
        Object v = m.get(key);
        if (v == null) return def != null ? def.toString() : null;
        return v.toString().trim();
    }

    private String normalize(String v) { return v == null ? null : v.toLowerCase().trim(); }
    private boolean validEmail(String e) { return e != null && e.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$"); }
}
