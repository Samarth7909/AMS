package com.ams.service.provisioning;

import java.util.*;

public class ZohoCliqConnector extends AbstractProviderConnector {

    @Override public String key() { return "zoho"; }
    @Override public String label() { return "Zoho Cliq"; }
    @Override public List<String> capabilities() { return List.of("create", "update"); }

    @Override
    public void validateConfiguration(Map<String, String> config) {
        if (str(config, "accessToken").isBlank()) throw new RuntimeException("Zoho Cliq access token is required.");
    }

    @Override
    public ProvisioningResult provision(String operation, Map<String, Object> user, Map<String, Object> link, Map<String, String> config) {
        try {
            return switch (operation) {
                case "create", "update" -> createOrUpdate(user, link, config);
                case "suspend" -> ProvisioningResult.skipped("Zoho Cliq does not expose account suspension.");
                case "delete" -> ProvisioningResult.skipped("Zoho Cliq does not expose account deletion.");
                default -> ProvisioningResult.skipped("Zoho Cliq does not support: " + operation);
            };
        } catch (Exception e) { throw new RuntimeException(e.getMessage(), e); }
    }

    private ProvisioningResult createOrUpdate(Map<String, Object> user, Map<String, Object> link, Map<String, String> config) throws Exception {
        Map<String, String> headers = Map.of("Authorization", "Zoho-oauthtoken " + config.get("accessToken"));
        String base = baseUrl(config);
        String identifier = (link != null && !str(link, "remoteId").isBlank()) ? str(link, "remoteId") : str(user, "email");

        Map<String, Object> existing = null;
        if (!identifier.isBlank()) {
            Map<String, Object> resp = get(base + "/api/v2/users/" + encode(identifier) + "?fields=all", headers);
            if ((int) resp.get("status") != 404) existing = assertStatus(resp, List.of(200), "Unable to locate Zoho Cliq user.");
        }

        if (existing != null) {
            String remoteId = str((Map<String, Object>) existing.getOrDefault("data", Map.of()), "id");
            if (remoteId.isBlank()) throw new RuntimeException("Zoho Cliq needs a remote user ID before it can update.");
            Map<String, Object> resp = put(base + "/api/v2/users/" + encode(remoteId), updatePayload(user), headers);
            Map<String, Object> body = assertStatus(resp, List.of(200), "Zoho Cliq user update failed.");
            Map<String, Object> data = (Map<String, Object>) body.getOrDefault("data", Map.of());
            return ProvisioningResult.success("Zoho Cliq user synchronized.", str(data, "id"), str(data, "email_id"), "active", (int) resp.get("status"), trimBody((String) resp.get("body")));
        }

        Map<String, Object> resp = post(base + "/api/v2/users", createPayload(user, config), headers);
        assertStatus(resp, List.of(200), "Zoho Cliq user creation failed.");
        return ProvisioningResult.success("Zoho Cliq user created.", null, str(user, "email"), "active", (int) resp.get("status"), null);
    }

    private Map<String, Object> createPayload(Map<String, Object> user, Map<String, String> config) {
        String[] names = splitName(str(user, "fullName"));
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("first_name", names[0]);
        record.put("last_name", names[1]);
        record.put("display_name", str(user, "fullName"));
        record.put("email_id", str(user, "email"));
        if (!str(user, "phone").isBlank()) record.put("mobile", str(user, "phone"));
        String teams = config.getOrDefault("teamIds", "");
        if (!teams.isBlank()) record.put("team_ids", Arrays.stream(teams.split(",")).map(String::trim).filter(s -> !s.isBlank()).toList());
        String channels = config.getOrDefault("channelIds", "");
        if (!channels.isBlank()) record.put("channel_ids", Arrays.stream(channels.split(",")).map(String::trim).filter(s -> !s.isBlank()).toList());
        return Map.of("users", List.of(record));
    }

    private Map<String, Object> updatePayload(Map<String, Object> user) {
        String[] names = splitName(str(user, "fullName"));
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("first_name", names[0]);
        p.put("last_name", names[1]);
        p.put("display_name", str(user, "fullName"));
        if (!str(user, "phone").isBlank()) p.put("mobile", str(user, "phone"));
        return p;
    }

    private String baseUrl(Map<String, String> config) {
        String base = config.getOrDefault("baseUrl", "https://cliq.zoho.com").trim();
        return base.isBlank() ? "https://cliq.zoho.com" : base.replaceAll("/$", "");
    }
}
