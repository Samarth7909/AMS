package com.ams.controller;

import com.ams.model.User;
import com.ams.security.AmsUserDetails;
import com.ams.security.Role;
import com.ams.service.*;
import com.ams.service.provisioning.ProvisioningService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.*;

@Controller
@RequiredArgsConstructor
public class UserController extends BaseController {

    private final UserService userService;
    private final WebhookService webhookService;
    private final ProvisioningService provisioningService;
    private final AuditService auditService;
    private final SettingService settingService;

    @GetMapping("/users")
    public String index(@RequestParam(required = false) String q, Model model) {
        requireRole("manager");
        model.addAttribute("title", "Users");
        model.addAttribute("users", userService.all(q));
        model.addAttribute("search", q != null ? q : "");
        model.addAttribute("roles", Role.all());
        model.addAttribute("currentUser", currentUser() != null ? currentUser().getUser() : null);
        model.addAttribute("settings", settingService.all());
        return "admin/users/index";
    }

    @GetMapping("/users/create")
    public String create(Model model) {
        requireRole("manager");
        model.addAttribute("title", "Add user");
        model.addAttribute("roles", availableRoles());
        model.addAttribute("userRecord", null);
        model.addAttribute("action", "/users");
        model.addAttribute("currentUser", currentUser() != null ? currentUser().getUser() : null);
        model.addAttribute("settings", settingService.all());
        return "admin/users/form";
    }

    @PostMapping("/users")
    public String store(@RequestParam Map<String, String> form, RedirectAttributes flash, HttpServletRequest req) {
        requireRole("manager");
        String error = validate(form, true);
        if (error != null) { flash.addFlashAttribute("error", error); return "redirect:/users/create"; }

        if (userService.findByEmail(form.get("organizationEmail")).isPresent()) {
            flash.addFlashAttribute("error", "A user with that organization email already exists.");
            return "redirect:/users/create";
        }

        User u = userService.create(toMap(form, true));
        Map<String, Object> sanitized = userService.sanitize(u);
        audit(auditService, "user.created", "user", String.valueOf(u.getId()), Map.of("email", u.getEmail()), req);
        webhookService.broadcastUserChange("user.created", sanitized, List.of());
        provisioningService.queueLifecycleSync("user.created", sanitized, null);

        flash.addFlashAttribute("successMsg", "User created successfully.");
        return "redirect:/users";
    }

    @GetMapping("/users/{id}/edit")
    public String edit(@PathVariable Long id, Model model, RedirectAttributes flash) {
        requireRole("manager");
        Optional<User> u = userService.findById(id);
        if (u.isEmpty()) { flash.addFlashAttribute("error", "User not found."); return "redirect:/users"; }
        model.addAttribute("title", "Edit user");
        model.addAttribute("roles", availableRoles());
        model.addAttribute("userRecord", u.get());
        model.addAttribute("action", "/users/" + id);
        model.addAttribute("currentUser", currentUser() != null ? currentUser().getUser() : null);
        model.addAttribute("settings", settingService.all());
        return "admin/users/form";
    }

    @PostMapping("/users/{id}")
    public String update(@PathVariable Long id, @RequestParam Map<String, String> form, RedirectAttributes flash, HttpServletRequest req) {
        requireRole("manager");
        Optional<User> existing = userService.findById(id);
        if (existing.isEmpty()) { flash.addFlashAttribute("error", "User not found."); return "redirect:/users"; }

        String error = validate(form, false);
        if (error != null) { flash.addFlashAttribute("error", error); return "redirect:/users/" + id + "/edit"; }

        Optional<User> emailOwner = userService.findByEmail(form.get("organizationEmail"));
        if (emailOwner.isPresent() && !emailOwner.get().getId().equals(id)) {
            flash.addFlashAttribute("error", "That organization email already belongs to another user.");
            return "redirect:/users/" + id + "/edit";
        }

        Map<String, Object> prev = userService.sanitize(existing.get());
        User u = userService.update(id, toMap(form, false));
        Map<String, Object> sanitized = userService.sanitize(u);
        audit(auditService, "user.updated", "user", String.valueOf(id), Map.of("email", u.getEmail()), req);
        webhookService.broadcastUserChange("user.updated", sanitized, List.of());
        provisioningService.queueLifecycleSync("user.updated", sanitized, prev);

        flash.addFlashAttribute("successMsg", "User updated successfully.");
        return "redirect:/users";
    }

    @PostMapping("/users/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes flash, HttpServletRequest req) {
        requireRole("admin");
        AmsUserDetails me = currentUser();
        if (me != null && me.getId().equals(id)) {
            flash.addFlashAttribute("error", "You cannot delete your own account.");
            return "redirect:/users";
        }
        Optional<User> u = userService.findById(id);
        if (u.isEmpty()) { flash.addFlashAttribute("error", "User not found."); return "redirect:/users"; }

        Map<String, Object> sanitized = userService.sanitize(u.get());
        userService.delete(id);
        audit(auditService, "user.deleted", "user", String.valueOf(id), Map.of("email", u.get().getEmail()), req);
        webhookService.broadcastUserChange("user.deleted", sanitized, List.of());
        provisioningService.queueLifecycleSync("user.deleted", sanitized, null);

        flash.addFlashAttribute("successMsg", "User deleted successfully.");
        return "redirect:/users";
    }

    private String validate(Map<String, String> form, boolean creating) {
        String email = form.getOrDefault("organizationEmail", "").trim().toLowerCase();
        String name = form.getOrDefault("fullName", "").trim();
        String password = form.getOrDefault("password", "");
        String role = form.getOrDefault("role", "user");

        if (email.isBlank() || !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) return "A valid organization email is required.";
        if (name.isBlank()) return "Full name is required.";
        if (creating && password.length() < 10) return "Password must be at least 10 characters.";
        if (!availableRoles().contains(role)) return "You cannot assign that role.";
        return null;
    }

    private Map<String, Object> toMap(Map<String, String> form, boolean creating) {
        Map<String, Object> m = new HashMap<>();
        m.put("externalId", form.get("externalId"));
        m.put("employeeId", form.get("employeeId"));
        m.put("fullName", form.getOrDefault("fullName", "").trim());
        m.put("email", form.getOrDefault("organizationEmail", "").trim().toLowerCase());
        m.put("personalEmail", form.get("personalEmail"));
        m.put("phone", form.get("phone"));
        m.put("department", form.get("department"));
        m.put("title", form.get("title"));
        m.put("role", form.getOrDefault("role", "user"));
        m.put("status", form.getOrDefault("status", "active"));
        String pw = form.getOrDefault("password", "");
        if (!pw.isBlank()) m.put("password", pw);
        return m;
    }

    private List<String> availableRoles() {
        AmsUserDetails u = currentUser();
        if (u == null) return List.of("user");
        return switch (u.getRole()) {
            case "super-admin" -> Role.all();
            case "admin" -> Role.all();
            case "it" -> List.of("user", "manager", "it");
            default -> List.of("user", "manager");
        };
    }
}
