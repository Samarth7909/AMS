package com.ams.service.provisioning;

import java.util.Map;

public interface ProviderConnector {
    String key();
    String label();
    java.util.List<String> capabilities();
    void validateConfiguration(Map<String, String> config);
    ProvisioningResult provision(String operation, Map<String, Object> user, Map<String, Object> link, Map<String, String> config);
}
