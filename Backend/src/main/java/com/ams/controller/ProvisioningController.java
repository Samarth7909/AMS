package com.ams.controller;

import com.ams.service.AuditService;
import com.ams.service.SettingService;
import com.ams.service.provisioning.ProvisioningService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Map;
import java.util.stream.Collectors;

@Controller
@RequiredArgsConstructor
public class ProvisioningController extends BaseController {

    private final ProvisioningService provisioningService;
    private final AuditService auditService;
    private final SettingService settingService;

    @GetMapping("/provisioning")
    public String index(Model model) {
        requireRole("admin");
        model.addAttribute("title", "Provisioning");
        model.addAttribute("providers", provisioningService.allProviderSummaries());
        model.addAttribute("jobs", provisioningService.recentJobs(40));
        model.addAttribute("links", provisioningService.recentLinks(20));
        model.addAttribute("stats", provisioningService.stats());
        model.addAttribute("currentUser", currentUser() != null ? currentUser().getUser() : null);
        model.addAttribute("settings", settingService.all());
        return "admin/provisioning/index";
    }

    @PostMapping("/provisioning/{provider}")
    public String save(@PathVariable String provider, @RequestParam Map<String, String> form,
                       RedirectAttributes flash, HttpServletRequest req) {
        requireRole("admin");
        try {
            // Convert camelCase form keys to camelCase config keys
            provisioningService.saveProviderConfig(provider, form);
            audit(auditService, "provisioning.provider.updated", "provisioning", provider, Map.of(), req);
            flash.addFlashAttribute("successMsg", capitalize(provider) + " provisioning settings saved.");
        } catch (Exception e) {
            flash.addFlashAttribute("errorMsg", "Unable to save provisioning settings: " + e.getMessage());
        }
        return "redirect:/provisioning";
    }

    @PostMapping("/provisioning/process")
    public String process(RedirectAttributes flash, HttpServletRequest req) {
        requireRole("admin");
        try {
            var results = provisioningService.processQueue(30);
            audit(auditService, "provisioning.queue.processed", "provisioning", "queue", Map.of("processed", results.size()), req);
            flash.addFlashAttribute("successMsg", "Provisioning queue processed. Jobs touched: " + results.size());
        } catch (Exception e) {
            flash.addFlashAttribute("errorMsg", "Provisioning queue failed: " + e.getMessage());
        }
        return "redirect:/provisioning";
    }

    private String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
