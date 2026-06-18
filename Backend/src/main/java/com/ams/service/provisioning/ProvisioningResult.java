package com.ams.service.provisioning;

import lombok.Getter;

@Getter
public class ProvisioningResult {
    private final String status;
    private final String message;
    private final String remoteId;
    private final String remoteEmail;
    private final String remoteStatus;
    private final Integer responseCode;
    private final String responseBody;

    private ProvisioningResult(String status, String message, String remoteId,
                                String remoteEmail, String remoteStatus,
                                Integer responseCode, String responseBody) {
        this.status = status;
        this.message = message;
        this.remoteId = remoteId;
        this.remoteEmail = remoteEmail;
        this.remoteStatus = remoteStatus;
        this.responseCode = responseCode;
        this.responseBody = responseBody;
    }

    public static ProvisioningResult success(String message, String remoteId, String remoteEmail,
                                              String remoteStatus, Integer responseCode, String responseBody) {
        return new ProvisioningResult("succeeded", message, remoteId, remoteEmail, remoteStatus, responseCode, responseBody);
    }

    public static ProvisioningResult failure(String message, Integer responseCode, String responseBody) {
        return new ProvisioningResult("failed", message, null, null, null, responseCode, responseBody);
    }

    public static ProvisioningResult skipped(String message) {
        return new ProvisioningResult("skipped", message, null, null, null, null, null);
    }

    public boolean succeeded() { return "succeeded".equals(status); }
}
