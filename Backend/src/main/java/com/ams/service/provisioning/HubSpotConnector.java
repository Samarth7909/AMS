package com.ams.service.provisioning;

import java.util.*;

public class HubSpotConnector extends AbstractProviderConnector {

    @Override public String key() { return "hubspot"; }
    @Override public String label() { return "HubSpot"; }
    @Override public List<String> capabilities() { return List.of("create", "update", "delete"); }

    @Override
    public void validateConfiguration(Map<String, String> config) {
        if (str(config, "accessToken").isBlank()) throw new RuntimeException("HubSpot private app token is required.");
    }

    @Override
    public ProvisioningResult provision(String operation, Map<String, Object> user, Map<String, Object> link, Map<String, String> config) {
        try {
            return switch (operation) {
                case "create", "update" -> createOrUpdate(user, link, config);
                case "delete" -> deleteUser(user, link, config);
                case "suspend" -> ProvisioningResult.skipped("HubSpot does not expose a suspend operation.");
                default -> ProvisioningResult.skipped("HubSpot does not support: " + operation);
            };
        } catch (Exception e) { throw new RuntimeException(e.getMessage(), e); }
    }

    private ProvisioningResult createOrUpdate(Map<String, Object> user, Map<String, Object> link, Map<String, String> config) throws Exception {
        Map<String, String> headers = Map.of("Authorization", "Bearer " + config.get("accessToken"));
        String identifier = hubspotId(user, link);
        boolean hasRemoteId = link != null && !str(link, "remoteId").isBlank();
        String getUrl = "https://api.hubapi.com/settings/v3/users/" + encode(identifier) + (hasRemoteId ? "" : "?idProperty=EMAIL");

        Map<String, Object> existing = null;
        Map<String, Object> getResp = get(getUrl, headers);
        if ((int) getResp.get("status") != 404) existing = assertStatus(getResp, List.of(200), "Unable to locate HubSpot user.");

        if (existing != null) {
            String putUrl = "https://api.hubapi.com/settings/v3/users/" + encode(identifier) + (hasRemoteId ? "" : "?idProperty=EMAIL");
            Map<String, Object> resp = put(putUrl, payload(user, config, false), headers);
            Map<String, Object> body = assertStatus(resp, List.of(200, 204), "HubSpot user update failed.");
            return ProvisioningResult.success("HubSpot user synchronized.", str(body, "id"), str(body, "email"), "active", (int) resp.get("status"), trimBody((String) resp.get("body")));
        }

        Map<String, Object> resp = post("https://api.hubapi.com/settings/v3/users/", payload(user, config, true), headers);
        Map<String, Object> body = assertStatus(resp, List.of(200, 201), "HubSpot user creation failed.");
        return ProvisioningResult.success("HubSpot user created.", str(body, "id"), str(body, "email"), "active", (int) resp.get("status"), trimBody((String) resp.get("body")));
    }

    private ProvisioningResult deleteUser(Map<String, Object> user, Map<String, Object> link, Map<String, String> config) throws Exception {
        Map<String, String> headers = Map.of("Authorization", "Bearer " + config.get("accessToken"));
        boolean hasRemoteId = link != null && !str(link, "remoteId").isBlank();
        String identifier = hubspotId(user, link);
        String url = "https://api.hubapi.com/settings/v3/users/" + encode(identifier) + (hasRemoteId ? "" : "?idProperty=EMAIL");
        Map<String, Object> resp = delete(url, headers);
        int status = (int) resp.get("status");
        if (List.of(200, 204, 404).contains(status))
            return ProvisioningResult.success("HubSpot user deleted.", identifier, str(user, "email"), "deleted", status, null);
        throw new RuntimeException("HubSpot user deletion failed.");
    }

    private Map<String, Object> payload(Map<String, Object> user, Map<String, String> config, boolean creating) {
        String[] names = splitName(str(user, "fullName"));
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("email", str(user, "email"));
        p.put("firstName", names[0]);
        p.put("lastName", names[1]);
        if (!str(config, "roleId").isBlank()) p.put("roleId", str(config, "roleId"));
        if (!str(config, "primaryTeamId").isBlank()) p.put("primaryTeamId", str(config, "primaryTeamId"));
        String secondary = config.getOrDefault("secondaryTeamIds", "");
        if (!secondary.isBlank()) p.put("secondaryTeamIds", Arrays.stream(secondary.split(",")).map(String::trim).filter(s -> !s.isBlank()).toList());
        if (creating) p.put("sendWelcomeEmail", bool(config, "sendWelcomeEmail", true));
        return p;
    }

    private String hubspotId(Map<String, Object> user, Map<String, Object> link) {
        if (link != null && !str(link, "remoteId").isBlank()) return str(link, "remoteId");
        return str(user, "email");
    }
}
