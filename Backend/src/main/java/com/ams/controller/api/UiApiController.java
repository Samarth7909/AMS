package com.ams.controller.api;

import com.ams.model.Webhook;
import com.ams.repository.WebhookRepository;
import com.ams.security.AmsUserDetails;
import com.ams.service.*;
import com.ams.service.provisioning.ProvisioningService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/ui")
@RequiredArgsConstructor
public class UiApiController {

    private final UserService userService;
    private final WebhookService webhookService;
    private final AuditService auditService;
    private final SettingService settingService;
    private final ApiTokenService apiTokenService;
    private final ProvisioningService provisioningService;
    private final WebhookRepository webhookRepo;

    // ── Current user ───────────────────────────────────────────────────────

    @GetMapping("/me")
    public ResponseEntity<?> me() {
        AmsUserDetails u = currentUser();
        if (u == null) return ResponseEntity.status(401).body(Map.of("message", "Not authenticated."));
        Map<String, Object> info = new HashMap<>();
        info.put("id", u.getId());
        info.put("email", u.getUsername());
        info.put("fullName", u.getUser().getFullName());
        info.put("role", u.getRole());
        info.put("status", u.getUser().getStatus());
        return ResponseEntity.ok(Map.of("user", info));
    }

    // ── Dashboard ──────────────────────────────────────────────────────────

    @GetMapping("/dashboard")
    public ResponseEntity<?> dashboard() {
        AmsUserDetails u = currentUser();
        if (u == null) return ResponseEntity.status(401).build();
        Map<String, Object> data = new HashMap<>();
        data.put("appName", settingService.get("app_name", "AMS"));
        data.put("orgName", settingService.get("organization_name", "Account Management System"));
        if (!"user".equals(u.getRole())) {
            data.put("totalUsers", userService.count());
            data.put("activeWebhooks", webhookService.countActiveOutbound());
            data.put("recentActivity", auditService.recent(12));
        }
        return ResponseEntity.ok(data);
    }

    // ── Settings ───────────────────────────────────────────────────────────

    @GetMapping("/settings")
    public ResponseEntity<?> settings() {
        if (!hasRole("admin")) return ResponseEntity.status(403).build();
        return ResponseEntity.ok(Map.of(
            "settings", settingService.all(),
            "tokens", apiTokenService.all()
        ));
    }

    @PostMapping("/settings/general")
    public ResponseEntity<?> saveGeneral(@RequestBody Map<String, String> body, HttpServletRequest req) {
        if (!hasRole("admin")) return ResponseEntity.status(403).build();
        settingService.set("app_name", body.getOrDefault("appName", "").trim());
        settingService.set("organization_name", body.getOrDefault("organizationName", "").trim());
        settingService.set("app_url", body.getOrDefault("appUrl", "").trim().replaceAll("/$", ""));
        settingService.set("update_manifest_url", body.getOrDefault("updateManifestUrl", "").trim());
        return ResponseEntity.ok(Map.of("message", "Saved."));
    }

    @PostMapping("/settings/api-token")
    public ResponseEntity<?> createToken(@RequestBody Map<String, String> body) {
        if (!hasRole("admin")) return ResponseEntity.status(403).build();
        String name = body.getOrDefault("name", "Primary API token").trim();
        String scopes = body.getOrDefault("scopes", "users:read,users:write,webhooks:receive").trim();
        String plain = "ams_" + UUID.randomUUID().toString().replace("-", "")
                + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        apiTokenService.create(name, plain, scopes, currentUser() != null ? currentUser().getId() : null);
        return ResponseEntity.ok(Map.of("plainToken", plain));
    }

    @DeleteMapping("/settings/api-token/{id}")
    public ResponseEntity<?> deleteToken(@PathVariable Long id) {
        if (!hasRole("admin")) return ResponseEntity.status(403).build();
        apiTokenService.delete(id);
        return ResponseEntity.ok(Map.of("message", "Deleted."));
    }

    @PostMapping("/settings/saml")
    public ResponseEntity<?> saveSaml(@RequestBody Map<String, String> body) {
        if (!hasRole("super-admin")) return ResponseEntity.status(403).build();
        settingService.set("saml_enabled", "1".equals(body.get("samlEnabled")) ? "1" : "0");
        settingService.set("saml_google_entity_id", body.getOrDefault("samlGoogleEntityId", "").trim());
        settingService.set("saml_google_sso_url", body.getOrDefault("samlGoogleSsoUrl", "").trim());
        settingService.set("saml_google_certificate", body.getOrDefault("samlGoogleCertificate", "").trim());
        settingService.set("saml_sp_entity_id", body.getOrDefault("samlSpEntityId", "").trim());
        settingService.set("saml_sp_acs_url", body.getOrDefault("samlSpAcsUrl", "").trim());
        settingService.set("saml_relay_state", body.getOrDefault("samlRelayState", "").trim());
        settingService.set("saml_nameid_format", body.getOrDefault("samlNameidFormat", "").trim());
        return ResponseEntity.ok(Map.of("message", "Saved."));
    }

    // ── Webhooks ───────────────────────────────────────────────────────────

    @GetMapping("/webhooks")
    public ResponseEntity<?> webhooks() {
        if (!hasRole("it")) return ResponseEntity.status(403).build();
        return ResponseEntity.ok(Map.of(
            "webhooks", webhookRepo.findAllByOrderByCreatedAtDesc(),
            "inboundSecret", settingService.get("inbound_webhook_secret", "")
        ));
    }

    @PostMapping("/webhooks")
    public ResponseEntity<?> createWebhook(@RequestBody Map<String, String> body) {
        if (!hasRole("it")) return ResponseEntity.status(403).build();
        Webhook w = new Webhook();
        w.setName(body.getOrDefault("name", "").trim());
        w.setEndpointUrl(body.getOrDefault("endpointUrl", "").trim());
        String secret = body.getOrDefault("sharedSecret", "").trim();
        w.setSharedSecret(secret.isBlank() ? null : secret);
        w.setDirection(body.getOrDefault("direction", "outbound"));
        w.setEvents(body.getOrDefault("events", "*").trim());
        w.setStatus(body.getOrDefault("status", "active"));
        webhookRepo.save(w);
        return ResponseEntity.ok(Map.of("message", "Created."));
    }

    @DeleteMapping("/webhooks/{id}")
    public ResponseEntity<?> deleteWebhook(@PathVariable Long id) {
        if (!hasRole("admin")) return ResponseEntity.status(403).build();
        webhookRepo.deleteById(id);
        return ResponseEntity.ok(Map.of("message", "Deleted."));
    }

    @PostMapping("/webhooks/process")
    public ResponseEntity<?> processWebhooks() {
        if (!hasRole("it")) return ResponseEntity.status(403).build();
        Map<String, Integer> result = webhookService.processPending(25);
        return ResponseEntity.ok(result);
    }

    // ── Provisioning ───────────────────────────────────────────────────────

    @GetMapping("/provisioning")
    public ResponseEntity<?> provisioning() {
        if (!hasRole("admin")) return ResponseEntity.status(403).build();
        return ResponseEntity.ok(Map.of(
            "providers", provisioningService.allProviderSummaries(),
            "jobs", provisioningService.recentJobs(40),
            "stats", provisioningService.stats()
        ));
    }

    @PostMapping("/provisioning/{provider}")
    public ResponseEntity<?> saveProvider(@PathVariable String provider, @RequestBody Map<String, String> body) {
        if (!hasRole("admin")) return ResponseEntity.status(403).build();
        try {
            provisioningService.saveProviderConfig(provider, body);
            return ResponseEntity.ok(Map.of("message", "Saved."));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/provisioning/process")
    public ResponseEntity<?> processProvisioning() {
        if (!hasRole("admin")) return ResponseEntity.status(403).build();
        var results = provisioningService.processQueue(30);
        return ResponseEntity.ok(Map.of("processed", results.size()));
    }

    // ── Helpers ────────────────────────────────────────────────────────────

    private AmsUserDetails currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AmsUserDetails u) return u;
        return null;
    }

    private boolean hasRole(String... required) {
        AmsUserDetails u = currentUser();
        if (u == null) return false;
        return com.ams.security.Role.allows(u.getRole(), required);
    }
}
