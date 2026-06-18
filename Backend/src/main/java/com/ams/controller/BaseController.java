package com.ams.controller;

import com.ams.security.AmsUserDetails;
import com.ams.security.Role;
import com.ams.service.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.ui.Model;

import java.util.Map;

public abstract class BaseController {

    protected AmsUserDetails currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AmsUserDetails u) return u;
        return null;
    }

    protected boolean hasRole(String... required) {
        AmsUserDetails u = currentUser();
        if (u == null) return false;
        return Role.allows(u.getRole(), required);
    }

    protected void requireRole(String... required) {
        if (!hasRole(required)) throw new org.springframework.security.access.AccessDeniedException("Access denied.");
    }

    protected String ip(HttpServletRequest req) {
        String xff = req.getHeader("X-Forwarded-For");
        return (xff != null && !xff.isBlank()) ? xff.split(",")[0].trim() : req.getRemoteAddr();
    }

    protected void audit(AuditService auditService, String action, String entityType, String entityId, Map<String, Object> details, HttpServletRequest req) {
        AmsUserDetails u = currentUser();
        auditService.log(u != null ? u.getId() : null, action, entityType, entityId, details, ip(req));
    }
}
