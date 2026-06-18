package com.ams.controller;

import com.ams.service.SettingService;
import com.ams.service.provisioning.ProvisioningService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
@RequiredArgsConstructor
public class DocumentationController extends BaseController {

    private final ProvisioningService provisioningService;
    private final SettingService settingService;

    @GetMapping("/documentation")
    public String index(Model model) {
        requireRole("it");
        model.addAttribute("title", "Documentation");
        model.addAttribute("providers", provisioningService.allProviderSummaries());
        model.addAttribute("currentUser", currentUser() != null ? currentUser().getUser() : null);
        model.addAttribute("settings", settingService.all());
        return "admin/documentation/index";
    }

    @GetMapping("/development")
    public String development(Model model) {
        requireRole("it");
        model.addAttribute("title", "Development");
        model.addAttribute("currentUser", currentUser() != null ? currentUser().getUser() : null);
        model.addAttribute("settings", settingService.all());
        return "admin/documentation/development";
    }
}
