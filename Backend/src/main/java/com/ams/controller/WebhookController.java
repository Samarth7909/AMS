package com.ams.controller;

import com.ams.model.Webhook;
import com.ams.repository.WebhookRepository;
import com.ams.service.*;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Map;

@Controller
@RequiredArgsConstructor
public class WebhookController extends BaseController {

    private final WebhookRepository webhookRepo;
    private final WebhookService webhookService;
    private final AuditService auditService;
    private final SettingService settingService;

    @GetMapping("/webhooks")
    public String index(Model model) {
        requireRole("it");
        model.addAttribute("title", "Webhooks");
        model.addAttribute("webhooks", webhookRepo.findAllByOrderByCreatedAtDesc());
        model.addAttribute("inboundSecret", settingService.get("inbound_webhook_secret", ""));
        model.addAttribute("currentUser", currentUser() != null ? currentUser().getUser() : null);
        model.addAttribute("settings", settingService.all());
        return "admin/webhooks/index";
    }

    @PostMapping("/webhooks")
    public String store(@RequestParam Map<String, String> form, RedirectAttributes flash, HttpServletRequest req) {
        requireRole("it");
        Webhook w = buildWebhook(new Webhook(), form);
        webhookRepo.save(w);
        audit(auditService, "webhook.created", "webhook", String.valueOf(w.getId()), Map.of("name", w.getName()), req);
        flash.addFlashAttribute("successMsg", "Webhook subscription created.");
        return "redirect:/webhooks";
    }

    @PostMapping("/webhooks/{id}")
    public String update(@PathVariable Long id, @RequestParam Map<String, String> form, RedirectAttributes flash, HttpServletRequest req) {
        requireRole("it");
        webhookRepo.findById(id).ifPresent(w -> {
            buildWebhook(w, form);
            webhookRepo.save(w);
            audit(auditService, "webhook.updated", "webhook", String.valueOf(id), Map.of("name", w.getName()), req);
        });
        flash.addFlashAttribute("successMsg", "Webhook subscription updated.");
        return "redirect:/webhooks";
    }

    @PostMapping("/webhooks/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes flash, HttpServletRequest req) {
        requireRole("admin");
        webhookRepo.deleteById(id);
        audit(auditService, "webhook.deleted", "webhook", String.valueOf(id), Map.of(), req);
        flash.addFlashAttribute("successMsg", "Webhook subscription removed.");
        return "redirect:/webhooks";
    }

    @PostMapping("/webhooks/process")
    public String process(RedirectAttributes flash, HttpServletRequest req) {
        requireRole("it");
        Map<String, Integer> result = webhookService.processPending(25);
        audit(auditService, "webhook.processed", "webhook", null, Map.of("success", result.get("success"), "failed", result.get("failed")), req);
        flash.addFlashAttribute("successMsg", "Webhook queue processed. Success: " + result.get("success") + ", Failed: " + result.get("failed"));
        return "redirect:/webhooks";
    }

    private Webhook buildWebhook(Webhook w, Map<String, String> form) {
        w.setName(form.getOrDefault("name", "").trim());
        w.setEndpointUrl(form.getOrDefault("endpointUrl", "").trim());
        String secret = form.getOrDefault("sharedSecret", "").trim();
        w.setSharedSecret(secret.isBlank() ? null : secret);
        w.setDirection(form.getOrDefault("direction", "outbound"));
        w.setEvents(form.getOrDefault("events", "*").trim());
        w.setStatus(form.getOrDefault("status", "active"));
        return w;
    }
}
