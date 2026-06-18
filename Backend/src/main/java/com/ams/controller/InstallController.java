package com.ams.controller;

import com.ams.service.InstallService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Map;

@Controller
public class InstallController {

    private final InstallService installService;

    public InstallController(InstallService installService) {
        this.installService = installService;
    }

    @GetMapping("/install")
    public String show(Model model) {
        if (installService.isInstalled()) return "redirect:/login";
        model.addAttribute("title", "Install Account Management System");
        return "install/index";
    }

    @PostMapping("/install")
    public String store(@RequestParam Map<String, String> form, RedirectAttributes flash) {
        if (installService.isInstalled()) return "redirect:/login";

        String appName = form.getOrDefault("appName", "").trim();
        String orgName = form.getOrDefault("organizationName", "").trim();
        String adminName = form.getOrDefault("adminName", "").trim();
        String adminEmail = form.getOrDefault("adminEmail", "").trim();
        String adminPassword = form.getOrDefault("adminPassword", "");

        if (appName.isBlank() || orgName.isBlank() || adminName.isBlank() || adminEmail.isBlank() || adminPassword.isBlank()) {
            flash.addFlashAttribute("errorMsg", "Please fill in all required fields.");
            return "redirect:/install";
        }
        if (!adminEmail.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            flash.addFlashAttribute("errorMsg", "Administrator email must be valid.");
            return "redirect:/install";
        }
        if (adminPassword.length() < 10) {
            flash.addFlashAttribute("errorMsg", "Administrator password must be at least 10 characters.");
            return "redirect:/install";
        }

        try {
            installService.install(form);
            flash.addFlashAttribute("successMsg", "Installation completed. Please restart the application and sign in.");
            return "redirect:/install?done";
        } catch (Exception e) {
            flash.addFlashAttribute("errorMsg", "Installation failed: " + e.getMessage());
            return "redirect:/install";
        }
    }

    @GetMapping("/")
    public String root() {
        return installService.isInstalled() ? "redirect:/dashboard" : "redirect:/install";
    }
}
