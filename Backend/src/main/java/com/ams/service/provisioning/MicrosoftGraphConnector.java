package com.ams.service.provisioning;

import java.util.*;

public class MicrosoftGraphConnector extends AbstractProviderConnector {

    @Override public String key() { return "microsoft"; }
    @Override public String label() { return "Microsoft 365 / Entra ID"; }
    @Override public List<String> capabilities() { return List.of("create", "update", "suspend", "delete"); }

    @Override
    public void validateConfiguration(Map<String, String> config) {
        if ("bearer".equals(config.getOrDefault("authMode", "client_credentials"))) {
            if (str(config, "accessToken").isBlank()) throw new RuntimeException("Microsoft bearer token is missing.");
            return;
        }
        for (String f : List.of("tenantId", "clientId", "clientSecret")) {
            if (str(config, f).isBlank()) throw new RuntimeException("Microsoft " + f + " is required.");
        }
    }

    @Override
    public ProvisioningResult provision(String operation, Map<String, Object> user, Map<String, Object> link, Map<String, String> config) {
        try {
            String token = accessToken(config);
            return switch (operation) {
                case "create", "update" -> createOrUpdate(token, user, link, config);
                case "suspend" -> setEnabled(token, user, link, false);
                case "delete" -> deleteUser(token, user, link);
                default -> ProvisioningResult.skipped("Microsoft Graph does not support: " + operation);
            };
        } catch (Exception e) { throw new RuntimeException(e.getMessage(), e); }
    }

    private ProvisioningResult createOrUpdate(String token, Map<String, Object> user, Map<String, Object> link, Map<String, String> config) throws Exception {
        String identifier = link != null ? remoteIdentifier(user, link) : str(user, "email");
        Map<String, Object> existing = findUser(token, identifier);
        Map<String, String> headers = Map.of("Authorization", "Bearer " + token);

        if (existing != null) {
            String id = str(existing, "id");
            Map<String, Object> resp = patch("https://graph.microsoft.com/v1.0/users/" + encode(id), updatePayload(user), headers);
            assertStatus(resp, List.of(204), "Microsoft user update failed.");
            Map<String, Object> fresh = findUser(token, id);
            String upn = fresh != null ? str(fresh, "userPrincipalName") : str(user, "email");
            return ProvisioningResult.success("Microsoft user synchronized.", id, upn, "active", (int) resp.get("status"), null);
        }

        Map<String, Object> resp = post("https://graph.microsoft.com/v1.0/users", createPayload(user, config), headers);
        Map<String, Object> body = assertStatus(resp, List.of(201), "Microsoft user creation failed.");
        return ProvisioningResult.success("Microsoft user created.", str(body, "id"), str(body, "userPrincipalName"), "active", (int) resp.get("status"), trimBody((String) resp.get("body")));
    }

    private ProvisioningResult setEnabled(String token, Map<String, Object> user, Map<String, Object> link, boolean enabled) throws Exception {
        String id = remoteIdentifier(user, link);
        Map<String, Object> resp = patch("https://graph.microsoft.com/v1.0/users/" + encode(id), Map.of("accountEnabled", enabled), Map.of("Authorization", "Bearer " + token));
        assertStatus(resp, List.of(204), "Microsoft user status update failed.");
        return ProvisioningResult.success(enabled ? "Microsoft user re-enabled." : "Microsoft user suspended.", id, str(user, "email"), enabled ? "active" : "suspended", (int) resp.get("status"), null);
    }

    private ProvisioningResult deleteUser(String token, Map<String, Object> user, Map<String, Object> link) throws Exception {
        String id = remoteIdentifier(user, link);
        Map<String, Object> resp = delete("https://graph.microsoft.com/v1.0/users/" + encode(id), Map.of("Authorization", "Bearer " + token));
        int status = (int) resp.get("status");
        if (List.of(202, 204, 404).contains(status))
            return ProvisioningResult.success("Microsoft user deleted.", id, str(user, "email"), "deleted", status, null);
        throw new RuntimeException("Microsoft user deletion failed.");
    }

    private Map<String, Object> findUser(String token, String identifier) throws Exception {
        Map<String, Object> resp = get("https://graph.microsoft.com/v1.0/users/" + encode(identifier), Map.of("Authorization", "Bearer " + token));
        if ((int) resp.get("status") == 404) return null;
        return assertStatus(resp, List.of(200), "Unable to locate Microsoft user.");
    }

    private Map<String, Object> createPayload(Map<String, Object> user, Map<String, String> config) {
        String[] names = splitName(str(user, "fullName"));
        String email = str(user, "email");
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("accountEnabled", !isSuspended(user));
        p.put("displayName", str(user, "fullName"));
        p.put("givenName", names[0]);
        p.put("surname", names[1]);
        p.put("mailNickname", email.contains("@") ? email.substring(0, email.indexOf('@')) : email);
        p.put("userPrincipalName", email);
        if (!str(user, "department").isBlank()) p.put("department", str(user, "department"));
        if (!str(user, "title").isBlank()) p.put("jobTitle", str(user, "title"));
        if (!str(user, "phone").isBlank()) p.put("mobilePhone", str(user, "phone"));
        p.put("passwordProfile", Map.of("forceChangePasswordNextSignIn", bool(config, "forcePasswordChange", true), "password", generatePassword(config, email)));
        return p;
    }

    private Map<String, Object> updatePayload(Map<String, Object> user) {
        String[] names = splitName(str(user, "fullName"));
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("accountEnabled", !isSuspended(user));
        p.put("displayName", str(user, "fullName"));
        p.put("givenName", names[0]);
        p.put("surname", names[1]);
        p.put("userPrincipalName", str(user, "email"));
        if (!str(user, "department").isBlank()) p.put("department", str(user, "department"));
        if (!str(user, "title").isBlank()) p.put("jobTitle", str(user, "title"));
        if (!str(user, "phone").isBlank()) p.put("mobilePhone", str(user, "phone"));
        return p;
    }

    private String accessToken(Map<String, String> config) throws Exception {
        if ("bearer".equals(config.getOrDefault("authMode", "client_credentials"))) return config.get("accessToken");
        String tenant = config.get("tenantId");
        Map<String, Object> resp = postForm("https://login.microsoftonline.com/" + encode(tenant) + "/oauth2/v2.0/token",
                Map.of("grant_type", "client_credentials", "client_id", config.get("clientId"),
                        "client_secret", config.get("clientSecret"), "scope", "https://graph.microsoft.com/.default"), Map.of());
        Map<String, Object> body = assertStatus(resp, List.of(200), "Unable to obtain Microsoft access token.");
        return (String) body.get("access_token");
    }
}
