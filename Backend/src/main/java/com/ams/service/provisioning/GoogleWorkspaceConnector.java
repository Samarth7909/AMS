package com.ams.service.provisioning;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.*;

public class GoogleWorkspaceConnector extends AbstractProviderConnector {

    @Override public String key() { return "google"; }
    @Override public String label() { return "Google Workspace"; }
    @Override public List<String> capabilities() { return List.of("create", "update", "suspend", "delete"); }

    @Override
    public void validateConfiguration(Map<String, String> config) {
        if ("bearer".equals(config.getOrDefault("authMode", "service_account"))) {
            if (str(config, "accessToken").isBlank()) throw new RuntimeException("Google Workspace bearer token is missing.");
            return;
        }
        if (str(config, "serviceAccountJson").isBlank()) throw new RuntimeException("Google Workspace service account JSON is required.");
        if (str(config, "delegatedAdminEmail").isBlank()) throw new RuntimeException("Google Workspace delegated admin email is required.");
    }

    @Override
    public ProvisioningResult provision(String operation, Map<String, Object> user, Map<String, Object> link, Map<String, String> config) {
        try {
            String token = accessToken(config);
            return switch (operation) {
                case "create", "update" -> createOrUpdate(token, user, link, config);
                case "suspend" -> suspendUser(token, user, link);
                case "delete" -> deleteUser(token, user, link);
                default -> ProvisioningResult.skipped("Google Workspace does not support: " + operation);
            };
        } catch (Exception e) { throw new RuntimeException(e.getMessage(), e); }
    }

    private ProvisioningResult createOrUpdate(String token, Map<String, Object> user, Map<String, Object> link, Map<String, String> config) throws Exception {
        String identifier = link != null ? remoteIdentifier(user, link) : str(user, "email");
        Map<String, Object> existing = findUser(token, identifier);
        Map<String, String> headers = Map.of("Authorization", "Bearer " + token);

        if (existing != null) {
            String id = str(existing, "id");
            Map<String, Object> resp = patch("https://admin.googleapis.com/admin/directory/v1/users/" + encode(id), updatePayload(user), headers);
            Map<String, Object> body = assertStatus(resp, List.of(200), "Google Workspace user update failed.");
            return ProvisioningResult.success("Google Workspace user synchronized.", str(body, "id"), str(body, "primaryEmail"), "active", (int) resp.get("status"), trimBody((String) resp.get("body")));
        }

        Map<String, Object> resp = post("https://admin.googleapis.com/admin/directory/v1/users", createPayload(user, config), headers);
        Map<String, Object> body = assertStatus(resp, List.of(200), "Google Workspace user creation failed.");
        return ProvisioningResult.success("Google Workspace user created.", str(body, "id"), str(body, "primaryEmail"), "active", (int) resp.get("status"), trimBody((String) resp.get("body")));
    }

    private ProvisioningResult suspendUser(String token, Map<String, Object> user, Map<String, Object> link) throws Exception {
        String id = remoteIdentifier(user, link);
        Map<String, Object> resp = patch("https://admin.googleapis.com/admin/directory/v1/users/" + encode(id), Map.of("suspended", true), Map.of("Authorization", "Bearer " + token));
        Map<String, Object> body = assertStatus(resp, List.of(200), "Google Workspace suspension failed.");
        return ProvisioningResult.success("Google Workspace user suspended.", str(body, "id"), str(body, "primaryEmail"), "suspended", (int) resp.get("status"), trimBody((String) resp.get("body")));
    }

    private ProvisioningResult deleteUser(String token, Map<String, Object> user, Map<String, Object> link) throws Exception {
        String id = remoteIdentifier(user, link);
        Map<String, Object> resp = delete("https://admin.googleapis.com/admin/directory/v1/users/" + encode(id), Map.of("Authorization", "Bearer " + token));
        int status = (int) resp.get("status");
        if (List.of(200, 204, 404).contains(status))
            return ProvisioningResult.success("Google Workspace user deleted.", id, str(user, "email"), "deleted", status, null);
        throw new RuntimeException("Google Workspace user deletion failed.");
    }

    private Map<String, Object> findUser(String token, String identifier) throws Exception {
        Map<String, Object> resp = get("https://admin.googleapis.com/admin/directory/v1/users/" + encode(identifier), Map.of("Authorization", "Bearer " + token));
        if ((int) resp.get("status") == 404) return null;
        return assertStatus(resp, List.of(200), "Unable to locate Google Workspace user.");
    }

    private Map<String, Object> createPayload(Map<String, Object> user, Map<String, String> config) {
        String[] names = splitName(str(user, "fullName"));
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("primaryEmail", str(user, "email"));
        p.put("name", Map.of("givenName", names[0], "familyName", names[1]));
        p.put("password", generatePassword(config, str(user, "email")));
        p.put("changePasswordAtNextLogin", bool(config, "forcePasswordChange", true));
        p.put("suspended", isSuspended(user));
        String ou = config.getOrDefault("orgUnitPath", "");
        if (!ou.isBlank()) p.put("orgUnitPath", ou);
        addOrgAndPhone(p, user);
        return p;
    }

    private Map<String, Object> updatePayload(Map<String, Object> user) {
        String[] names = splitName(str(user, "fullName"));
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("name", Map.of("givenName", names[0], "familyName", names[1]));
        p.put("primaryEmail", str(user, "email"));
        p.put("suspended", isSuspended(user));
        addOrgAndPhone(p, user);
        return p;
    }

    private void addOrgAndPhone(Map<String, Object> p, Map<String, Object> user) {
        String dept = str(user, "department"), title = str(user, "title");
        if (!dept.isBlank() || !title.isBlank())
            p.put("organizations", List.of(Map.of("primary", true, "department", dept, "title", title)));
        String phone = str(user, "phone");
        if (!phone.isBlank())
            p.put("phones", List.of(Map.of("value", phone, "type", "work", "primary", true)));
    }

    private String accessToken(Map<String, String> config) throws Exception {
        if ("bearer".equals(config.getOrDefault("authMode", "service_account")))
            return config.get("accessToken");

        Map<String, Object> sa = MAPPER.readValue(config.get("serviceAccountJson"), Map.class);
        long now = System.currentTimeMillis() / 1000;
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("iss", sa.get("client_email"));
        claims.put("sub", config.get("delegatedAdminEmail"));
        claims.put("scope", "https://www.googleapis.com/auth/admin.directory.user");
        claims.put("aud", "https://oauth2.googleapis.com/token");
        claims.put("iat", now);
        claims.put("exp", now + 3600);

        String assertion = buildJwt(claims, (String) sa.get("private_key"));
        Map<String, Object> resp = postForm("https://oauth2.googleapis.com/token",
                Map.of("grant_type", "urn:ietf:params:oauth:grant-type:jwt-bearer", "assertion", assertion), Map.of());
        Map<String, Object> body = assertStatus(resp, List.of(200), "Unable to obtain Google access token.");
        return (String) body.get("access_token");
    }

    private String buildJwt(Map<String, Object> claims, String pem) throws Exception {
        String header = b64url(MAPPER.writeValueAsBytes(Map.of("alg", "RS256", "typ", "JWT")));
        String payload = b64url(MAPPER.writeValueAsBytes(claims));
        String input = header + "." + payload;
        String keyPem = pem.replaceAll("-----.*?-----", "").replaceAll("\\s", "");
        byte[] keyBytes = Base64.getDecoder().decode(keyPem);
        PrivateKey pk = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(keyBytes));
        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(pk);
        sig.update(input.getBytes());
        return input + "." + b64url(sig.sign());
    }

    private String b64url(byte[] data) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }
}
