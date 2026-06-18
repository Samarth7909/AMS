package com.ams.controller;

import com.ams.service.*;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Map;

@Controller
@RequiredArgsConstructor
public class UpdateController extends BaseController {

    private final UpdaterService updaterService;
    private final AuditService auditService;
    private final SettingService settingService;

    @GetMapping("/updates")
    public String index(Model model) {
        requireRole("admin");
        Map<String, Object> remoteManifest = Map.of();
        String manifestError = null;
        try {
            remoteManifest = updaterService.fetchRemoteManifest();
        } catch (Exception e) {
            if (!settingService.get("update_manifest_url", "").isBlank()) manifestError = e.getMessage();
        }
        model.addAttribute("title", "Updates");
        model.addAttribute("history", updaterService.history());
        model.addAttribute("remoteManifest", remoteManifest);
        model.addAttribute("manifestError", manifestError);
        model.addAttribute("settings", settingService.all());
        model.addAttribute("currentUser", currentUser() != null ? currentUser().getUser() : null);
        return "admin/updates/index";
    }

    @PostMapping("/updates/upload")
    public String upload(@RequestParam("package") MultipartFile file, RedirectAttributes flash, HttpServletRequest req) {
        requireRole("admin");
        if (file.isEmpty()) { flash.addFlashAttribute("error", "Please choose a valid ZIP update package."); return "redirect:/updates"; }
        try {
            Map<String, Object> manifest = updaterService.applyZip(file.getInputStream(), "upload");
            audit(auditService, "update.installed", "update", null, Map.of("version", String.valueOf(manifest.get("version"))), req);
            flash.addFlashAttribute("successMsg", "Update installed: version " + manifest.get("version"));
        } catch (Exception e) {
            flash.addFlashAttribute("errorMsg", "Update failed: " + e.getMessage());
        }
        return "redirect:/updates";
    }

    @PostMapping("/updates/remote")
    public String applyRemote(@RequestParam String packageUrl, @RequestParam(required = false) String packageSha256,
                               RedirectAttributes flash, HttpServletRequest req) {
        requireRole("admin");
        try {
            Map<String, Object> manifest = updaterService.applyRemote(packageUrl, packageSha256);
            audit(auditService, "update.installed.remote", "update", null, Map.of("version", String.valueOf(manifest.get("version"))), req);
            flash.addFlashAttribute("successMsg", "Remote update installed: version " + manifest.get("version"));
        } catch (Exception e) {
            flash.addFlashAttribute("errorMsg", "Remote update failed: " + e.getMessage());
        }
        return "redirect:/updates";
    }
}
