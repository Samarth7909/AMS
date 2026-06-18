package com.ams.service;

import com.ams.model.AuditLog;
import com.ams.repository.AuditLogRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditLogRepository repo;
    private final ObjectMapper mapper;

    public void log(Long userId, String action, String entityType, String entityId, Map<String, Object> details, String ip) {
        AuditLog log = new AuditLog();
        log.setUserId(userId);
        log.setAction(action);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setIpAddress(ip != null ? ip : "127.0.0.1");
        try {
            log.setDetails(mapper.writeValueAsString(details != null ? details : Map.of()));
        } catch (Exception e) {
            log.setDetails("{}");
        }
        repo.save(log);
    }

    public List<AuditLog> recent(int limit) {
        return repo.findRecent(limit);
    }
}
