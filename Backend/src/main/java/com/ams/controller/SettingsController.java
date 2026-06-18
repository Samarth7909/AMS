package com.ams.controller;

import com.ams.model.ApiToken;
import com.ams.service.*;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.*;

@Controller
@RequiredArgsConstructor
public class SettingsController extends BaseController {

    private final SettingService settingService;
    private final ApiTokenService apiTokenService;
    private final AuditService auditService;

    @GetMapping("/settings")
    public String index(Model model) {
        requireRole("admin");
        model.addAttribute("title", "Settings");
        model.addAttribute("settings", settingService.all());
        model.addAttribute("tokens", apiTokenService.all());
        model.addAttribute("currentUser", currentUser() != null ? currentUser().getUser() : null);
        return "admin/settings/index";
    }

    @PostMapping("/settings/general")
    public String saveGeneral(@RequestParam Map<String, String> form, RedirectAttributes flash, HttpServletRequest req) {
        requireRole("admin");
        settingService.set("app_name", form.getOrDefault("appName", "").trim());
        settingService.set("organization_name", form.getOrDefault("organizationName", "").trim());
        settingService.set("app_url", form.getOrDefault("appUrl", "").trim().replaceAll("/$", ""));
        settingService.set("update_manifest_url", form.getOrDefault("updateManifestUrl", "").trim());
        audit(auditService, "settings.general.updated", "settings", "general", Map.of(), req);
        flash.addFlashAttribute("successMsg", "General settings saved.");
        return "redirect:/settings";
    }

    @PostMapping("/settings/api-token")
    public String createToken(@RequestParam Map<String, String> form, RedirectAttributes flash, HttpServletRequest req) {
        requireRole("admin");
        String name = form.getOrDefault("name", "Primary API token").trim();
        String scopes = form.getOrDefault("scopes", "users:read,users:write,webhooks:receive").trim();
        String plain = "ams_" + UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        apiTokenService.create(name, plain, scopes, currentUser() != null ? currentUser().getId() : null);
        audit(auditService, "api_token.created", "api_token", null, Map.of("name", name), req);
        flash.addFlashAttribute("plainToken", plain);
        flash.addFlashAttribute("successMsg", "API token created. Copy it now — only the hash is stored.");
        return "redirect:/settings";
    }

    @PostMapping("/settings/api-token/{id}/delete")
    public String deleteToken(@PathVariable Long id, RedirectAttributes flash, HttpServletRequest req) {
        requireRole("admin");
        apiTokenService.delete(id);
        audit(auditService, "api_token.deleted", "api_token", String.valueOf(id), Map.of(), req);
        flash.addFlashAttribute("successMsg", "API token deleted.");
        return "redirect:/settings";
    }

    @PostMapping("/settings/saml")
    public String saveSaml(@RequestParam Map<String, String> form, RedirectAttributes flash, HttpServletRequest req) {
        requireRole("admin");
        settingService.set("saml_enabled", "1".equals(form.get("samlEnabled")) ? "1" : "0");
        settingService.set("saml_google_entity_id", form.getOrDefault("samlGoogleEntityId", "").trim());
        settingService.set("saml_google_sso_url", form.getOrDefault("samlGoogleSsoUrl", "").trim());
        settingService.set("saml_google_certificate", form.getOrDefault("samlGoogleCertificate", "").trim());
        settingService.set("saml_sp_entity_id", form.getOrDefault("samlSpEntityId", "").trim());
        settingService.set("saml_sp_acs_url", form.getOrDefault("samlSpAcsUrl", "").trim());
        settingService.set("saml_relay_state", form.getOrDefault("samlRelayState", "").trim());
        settingService.set("saml_nameid_format", form.getOrDefault("samlNameidFormat", "").trim());
        audit(auditService, "settings.saml.updated", "settings", "saml", Map.of(), req);
        flash.addFlashAttribute("successMsg", "SAML settings saved.");
        return "redirect:/settings";
    }
}
