package com.ams.service;

import com.ams.model.User;
import com.ams.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository repo;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper mapper;

    public List<User> all(String search) {
        if (search != null && !search.isBlank()) return repo.search(search.trim());
        return repo.findAllOrderByCreatedAtDesc();
    }

    public Optional<User> findById(Long id) { return repo.findById(id); }
    public Optional<User> findByEmail(String email) { return repo.findByEmail(email.toLowerCase().trim()); }
    public Optional<User> findByExternalId(String externalId) { return repo.findByExternalId(externalId); }
    public long count() { return repo.count(); }

    @Transactional
    public User create(Map<String, Object> data) {
        User u = new User();
        applyData(u, data, true);
        return repo.save(u);
    }

    @Transactional
    public User update(Long id, Map<String, Object> data) {
        User u = repo.findById(id).orElseThrow(() -> new IllegalArgumentException("User not found"));
        applyData(u, data, false);
        return repo.save(u);
    }

    @Transactional
    public void delete(Long id) { repo.deleteById(id); }

    @Transactional
    public User upsertByExternal(Map<String, Object> data) {
        String externalId = (String) data.get("externalId");
        String email = normalize((String) data.get("email"));

        User u = null;
        if (externalId != null && !externalId.isBlank()) u = repo.findByExternalId(externalId).orElse(null);
        if (u == null && email != null && !email.isBlank()) u = repo.findByEmail(email).orElse(null);
        if (u == null && (email == null || email.isBlank())) return null;

        if (u == null) {
            u = new User();
            applyData(u, data, true);
        } else {
            applyData(u, data, false);
        }
        u.setLastSyncedAt(LocalDateTime.now());
        return repo.save(u);
    }

    public Map<String, Object> sanitize(User u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.getId());
        m.put("uuid", u.getUuid());
        m.put("external_id", u.getExternalId());
        m.put("employee_id", u.getEmployeeId());
        m.put("full_name", u.getFullName());
        m.put("email", u.getEmail());
        m.put("organization_email", u.getEmail());
        m.put("personal_email", u.getPersonalEmail());
        m.put("phone", u.getPhone());
        m.put("department", u.getDepartment());
        m.put("title", u.getTitle());
        m.put("role", u.getRole());
        m.put("status", u.getStatus());
        m.put("source", u.getSource());
        m.put("last_synced_at", u.getLastSyncedAt());
        m.put("created_at", u.getCreatedAt());
        m.put("updated_at", u.getUpdatedAt());
        // decode metadata
        Object meta = u.getMetadata();
        if (meta instanceof String s && !s.isBlank()) {
            try { meta = mapper.readValue(s, Map.class); } catch (Exception ignored) {}
        }
        m.put("metadata", meta != null ? meta : Map.of());
        return m;
    }

    private void applyData(User u, Map<String, Object> d, boolean creating) {
        if (d.containsKey("externalId")) u.setExternalId(blank((String) d.get("externalId")));
        if (d.containsKey("employeeId")) u.setEmployeeId(blank((String) d.get("employeeId")));
        if (d.containsKey("fullName")) u.setFullName((String) d.get("fullName"));
        if (d.containsKey("email")) u.setEmail(normalize((String) d.get("email")));
        if (d.containsKey("personalEmail")) u.setPersonalEmail(blank(normalize((String) d.get("personalEmail"))));
        if (d.containsKey("phone")) u.setPhone(blank((String) d.get("phone")));
        if (d.containsKey("department")) u.setDepartment(blank((String) d.get("department")));
        if (d.containsKey("title")) u.setTitle(blank((String) d.get("title")));
        if (d.containsKey("role")) u.setRole((String) d.get("role"));
        if (d.containsKey("status")) u.setStatus((String) d.get("status"));
        if (d.containsKey("source")) u.setSource((String) d.get("source"));
        if (d.containsKey("metadata")) {
            Object meta = d.get("metadata");
            if (meta instanceof Map) {
                try { u.setMetadata(mapper.writeValueAsString(meta)); } catch (Exception ignored) {}
            } else if (meta instanceof String s) {
                u.setMetadata(s.isBlank() ? null : s);
            }
        }
        if (d.containsKey("password")) {
            String pw = (String) d.get("password");
            if (pw != null && !pw.isBlank()) u.setPasswordHash(passwordEncoder.encode(pw));
        }
        if (d.containsKey("passwordHash")) {
            u.setPasswordHash((String) d.get("passwordHash"));
        }
        if (creating && u.getRole() == null) u.setRole("user");
        if (creating && u.getStatus() == null) u.setStatus("active");
        if (creating && u.getSource() == null) u.setSource("local");
    }

    private String normalize(String v) { return v == null ? null : v.toLowerCase().trim(); }
    private String blank(String v) { return (v == null || v.isBlank()) ? null : v.trim(); }
}
