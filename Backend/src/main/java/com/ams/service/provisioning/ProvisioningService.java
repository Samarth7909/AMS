package com.ams.service.provisioning;

import com.ams.model.ProvisioningJob;
import com.ams.model.ProvisioningLink;
import com.ams.model.User;
import com.ams.repository.ProvisioningJobRepository;
import com.ams.repository.ProvisioningLinkRepository;
import com.ams.repository.UserRepository;
import com.ams.service.SettingService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProvisioningService {

    private final ProvisioningJobRepository jobRepo;
    private final ProvisioningLinkRepository linkRepo;
    private final UserRepository userRepo;
    private final SettingService settings;
    private final ObjectMapper mapper;

    private static final Map<String, ProviderConnector> CONNECTORS = Map.of(
            "google", new GoogleWorkspaceConnector(),
            "microsoft", new MicrosoftGraphConnector(),
            "hubspot", new HubSpotConnector(),
            "zoho", new ZohoCliqConnector()
    );

    private static final Map<String, List<String>> CAPABILITIES = Map.of(
            "google", List.of("create", "update", "suspend", "delete"),
            "microsoft", List.of("create", "update", "suspend", "delete"),
            "hubspot", List.of("create", "update", "delete"),
            "zoho", List.of("create", "update")
    );

    @Transactional
    public void queueLifecycleSync(String event, Map<String, Object> user, Map<String, Object> previous) {
        String operation = operationForEvent(event, user, previous);
        if (operation == null) return;
        Long userId = user.get("id") instanceof Number n ? n.longValue() : null;
        if (userId == null) return;

        for (String provider : CONNECTORS.keySet()) {
            Map<String, String> config = providerConfig(provider);
            if (!isEnabled(config)) continue;

            List<String> caps = CAPABILITIES.getOrDefault(provider, List.of());
            if (!caps.contains(operation)) {
                createJob(provider, userId, operation, user, previous, "skipped", caps.isEmpty() ? "Not supported." : provider + " does not support " + operation + ".", 1);
                continue;
            }

            String configError = configError(provider, config);
            if (configError != null) {
                createJob(provider, userId, operation, user, previous, "failed", configError, 1);
                continue;
            }

            ProvisioningJob job = createJob(provider, userId, operation, user, previous, "pending", null, 3);
            processJob(job);
        }
    }

    @Transactional
    public List<ProvisioningJob> processQueue(int limit) {
        List<ProvisioningJob> jobs = jobRepo.findNextPending(limit);
        jobs.forEach(this::processJob);
        return jobs;
    }

    public List<ProvisioningJob> recentJobs(int limit) { return jobRepo.findRecent(limit); }
    public List<ProvisioningLink> recentLinks(int limit) { return linkRepo.findRecent(limit); }

    public Map<String, Long> stats() {
        return Map.of(
                "pending", jobRepo.countByStatus("pending"),
                "failed", jobRepo.countByStatus("failed"),
                "healthyLinks", linkRepo.countHealthy()
        );
    }

    public Map<String, Object> providerSummary(String provider) {
        Map<String, String> config = providerConfig(provider);
        boolean enabled = isEnabled(config);
        String error = enabled ? configError(provider, config) : null;
        return Map.of(
                "key", provider,
                "label", CONNECTORS.get(provider).label(),
                "capabilities", CAPABILITIES.getOrDefault(provider, List.of()),
                "enabled", enabled,
                "configured", !enabled || error == null,
                "configurationError", error != null ? error : "",
                "config", config
        );
    }

    public Map<String, Map<String, Object>> allProviderSummaries() {
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        for (String p : List.of("google", "microsoft", "hubspot", "zoho")) result.put(p, providerSummary(p));
        return result;
    }

    @Transactional
    public void saveProviderConfig(String provider, Map<String, String> input) {
        if (!CONNECTORS.containsKey(provider)) throw new RuntimeException("Unknown provider: " + provider);
        Map<String, String> current = providerConfig(provider);
        current.putAll(input);
        current.put("enabled", "1".equals(input.get("enabled")) ? "1" : "0");
        try { settings.set("provisioning_" + provider, mapper.writeValueAsString(current)); }
        catch (Exception e) { throw new RuntimeException(e); }
    }

    private void processJob(ProvisioningJob job) {
        if (List.of("succeeded", "skipped").contains(job.getStatus())) return;
        Map<String, String> config = providerConfig(job.getProvider());
        ProviderConnector connector = CONNECTORS.get(job.getProvider());
        if (connector == null) return;

        job.setStatus("processing");
        job.setAttempts(job.getAttempts() + 1);
        jobRepo.save(job);

        try {
            Map<String, Object> payload = mapper.readValue(job.getPayload(), new TypeReference<>() {});
            Map<String, Object> user = (Map<String, Object>) payload.getOrDefault("user", Map.of());
            Long userId = job.getUserId();
            Optional<ProvisioningLink> linkOpt = linkRepo.findByProviderAndUserId(job.getProvider(), userId);
            Map<String, Object> link = linkOpt.map(this::linkToMap).orElse(null);

            ProvisioningResult result = connector.provision(job.getOperation(), user, link, config);

            job.setStatus(result.getStatus());
            job.setLastError(result.getMessage());
            job.setResponseCode(result.getResponseCode());
            job.setResponseBody(result.getResponseBody() != null ? result.getResponseBody().substring(0, Math.min(result.getResponseBody().length(), 12000)) : null);
            job.setProcessedAt(LocalDateTime.now());
            jobRepo.save(job);

            if (result.succeeded()) {
                if ("delete".equals(job.getOperation())) {
                    linkRepo.findByProviderAndUserId(job.getProvider(), userId).ifPresent(linkRepo::delete);
                } else {
                    upsertLink(job.getProvider(), userId, result, job.getOperation(), user);
                    userRepo.findById(userId).ifPresent(u -> { u.setLastSyncedAt(LocalDateTime.now()); userRepo.save(u); });
                }
            } else {
                upsertLinkFailure(job.getProvider(), userId, result, job.getOperation(), user, link);
            }
        } catch (Exception e) {
            job.setStatus("failed");
            job.setLastError(e.getMessage());
            job.setProcessedAt(LocalDateTime.now());
            jobRepo.save(job);
            log.error("Provisioning job {} failed: {}", job.getId(), e.getMessage());
        }
    }

    private ProvisioningJob createJob(String provider, Long userId, String operation,
                                       Map<String, Object> user, Map<String, Object> previous,
                                       String status, String error, int maxAttempts) {
        ProvisioningJob job = new ProvisioningJob();
        job.setProvider(provider);
        job.setUserId(userId);
        job.setOperation(operation);
        job.setStatus(status);
        job.setLastError(error);
        job.setMaxAttempts(maxAttempts);
        if ("skipped".equals(status) || "failed".equals(status)) {
            job.setAttempts(1);
            job.setProcessedAt(LocalDateTime.now());
        }
        try {
            job.setPayload(mapper.writeValueAsString(Map.of("user", user != null ? user : Map.of(), "previous", previous != null ? previous : Map.of(), "event", operation)));
        } catch (Exception e) { job.setPayload("{}"); }
        return jobRepo.save(job);
    }

    private void upsertLink(String provider, Long userId, ProvisioningResult result, String operation, Map<String, Object> user) {
        ProvisioningLink link = linkRepo.findByProviderAndUserId(provider, userId).orElseGet(() -> { ProvisioningLink l = new ProvisioningLink(); l.setProvider(provider); l.setUserId(userId); return l; });
        if (result.getRemoteId() != null) link.setRemoteId(result.getRemoteId());
        if (result.getRemoteEmail() != null) link.setRemoteEmail(result.getRemoteEmail());
        link.setRemoteStatus(result.getRemoteStatus());
        link.setLastOperation(operation);
        link.setLastResult(result.getStatus());
        link.setLastError(null);
        link.setLastSyncedAt(LocalDateTime.now());
        linkRepo.save(link);
    }

    private void upsertLinkFailure(String provider, Long userId, ProvisioningResult result, String operation, Map<String, Object> user, Map<String, Object> existingLink) {
        ProvisioningLink link = linkRepo.findByProviderAndUserId(provider, userId).orElseGet(() -> { ProvisioningLink l = new ProvisioningLink(); l.setProvider(provider); l.setUserId(userId); return l; });
        link.setLastOperation(operation);
        link.setLastResult(result.getStatus());
        link.setLastError(result.getMessage());
        link.setLastSyncedAt(LocalDateTime.now());
        linkRepo.save(link);
    }

    private Map<String, Object> linkToMap(ProvisioningLink l) {
        Map<String, Object> m = new HashMap<>();
        m.put("remoteId", l.getRemoteId());
        m.put("remoteEmail", l.getRemoteEmail());
        m.put("remoteStatus", l.getRemoteStatus());
        return m;
    }

    private String operationForEvent(String event, Map<String, Object> user, Map<String, Object> previous) {
        return switch (event) {
            case "user.created" -> "create";
            case "user.deleted" -> "delete";
            case "user.updated" -> {
                String status = String.valueOf(user.getOrDefault("status", "active")).toLowerCase();
                String oldStatus = previous != null ? String.valueOf(previous.getOrDefault("status", "active")).toLowerCase() : "active";
                boolean nowSuspended = List.of("inactive", "suspended").contains(status);
                boolean wasSuspended = List.of("inactive", "suspended").contains(oldStatus);
                yield (nowSuspended && !wasSuspended) ? "suspend" : "update";
            }
            default -> null;
        };
    }

    private Map<String, String> providerConfig(String provider) {
        String raw = settings.get("provisioning_" + provider, "{}");
        try { return mapper.readValue(raw, new TypeReference<>() {}); }
        catch (Exception e) { return new HashMap<>(); }
    }

    private boolean isEnabled(Map<String, String> config) {
        return List.of("1", "true", "yes", "on").contains(config.getOrDefault("enabled", "0").toLowerCase());
    }

    private String configError(String provider, Map<String, String> config) {
        try { CONNECTORS.get(provider).validateConfiguration(config); return null; }
        catch (Exception e) { return e.getMessage(); }
    }
}
