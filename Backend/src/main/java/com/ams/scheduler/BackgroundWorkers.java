package com.ams.scheduler;

import com.ams.service.WebhookService;
import com.ams.service.provisioning.ProvisioningService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class BackgroundWorkers {

    private final WebhookService webhookService;
    private final ProvisioningService provisioningService;

    @Scheduled(fixedDelay = 60_000)
    public void processWebhooks() {
        try {
            Map<String, Integer> result = webhookService.processPending(25);
            if (result.get("success") > 0 || result.get("failed") > 0) {
                log.info("[Webhooks] success={} failed={}", result.get("success"), result.get("failed"));
            }
        } catch (Exception e) {
            log.error("[Webhooks] Worker error: {}", e.getMessage());
        }
    }

    @Scheduled(fixedDelay = 60_000)
    public void processProvisioning() {
        try {
            var jobs = provisioningService.processQueue(30);
            if (!jobs.isEmpty()) log.info("[Provisioning] Processed {} jobs", jobs.size());
        } catch (Exception e) {
            log.error("[Provisioning] Worker error: {}", e.getMessage());
        }
    }
}
