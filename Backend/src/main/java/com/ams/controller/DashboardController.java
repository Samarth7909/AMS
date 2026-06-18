package com.ams.controller;

import com.ams.security.AmsUserDetails;
import com.ams.service.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
@RequiredArgsConstructor
public class DashboardController extends BaseController {

    private final UserService userService;
    private final WebhookService webhookService;
    private final AuditService auditService;
    private final SettingService settingService;

    @GetMapping("/dashboard")
    public String index(Model model) {
        AmsUserDetails u = currentUser();
        model.addAttribute("title", "Dashboard");
        model.addAttribute("settings", settingService.all());
        model.addAttribute("currentUser", u != null ? u.getUser() : null);

        if (u != null && "user".equals(u.getRole())) {
            model.addAttribute("selfServiceOnly", true);
            model.addAttribute("totalUsers", 0L);
            model.addAttribute("activeWebhooks", 0L);
            model.addAttribute("recentActivity", java.util.List.of());
        } else {
            model.addAttribute("selfServiceOnly", false);
            model.addAttribute("totalUsers", userService.count());
            model.addAttribute("activeWebhooks", webhookService.countActiveOutbound());
            model.addAttribute("recentActivity", auditService.recent(12));
        }
        return "admin/dashboard";
    }
}
