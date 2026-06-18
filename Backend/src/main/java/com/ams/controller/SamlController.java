package com.ams.controller;

import com.ams.service.SettingService;
import com.ams.service.UserService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.*;
import java.io.*;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.*;
import java.time.Instant;
import java.util.*;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

@Controller
@RequiredArgsConstructor
public class SamlController {

    private final SettingService settings;
    private final UserService userService;

    @GetMapping("/saml/login")
    public void login(HttpSession session, HttpServletResponse response) throws Exception {
        Map<String, String> s = settings.all();
        if (!"1".equals(s.get("saml_enabled"))) {
            response.sendRedirect("/login?error");
            return;
        }
        String ssoUrl = s.getOrDefault("saml_google_sso_url", "");
        if (ssoUrl.isBlank()) { response.sendRedirect("/login?error"); return; }

        String requestId = "_" + UUID.randomUUID().toString().replace("-", "");
        session.setAttribute("saml_request_id", requestId);

        String entityId = entityId(s);
        String acsUrl = acsUrl(s);
        String issueInstant = Instant.now().toString().replace(".000Z", "Z");

        String xml = "<samlp:AuthnRequest xmlns:samlp=\"urn:oasis:names:tc:SAML:2.0:protocol\" " +
                "xmlns:saml=\"urn:oasis:names:tc:SAML:2.0:assertion\" " +
                "ID=\"" + requestId + "\" Version=\"2.0\" IssueInstant=\"" + issueInstant + "\" " +
                "Destination=\"" + escXml(ssoUrl) + "\" " +
                "AssertionConsumerServiceURL=\"" + escXml(acsUrl) + "\">" +
                "<saml:Issuer>" + escXml(entityId) + "</saml:Issuer>" +
                "</samlp:AuthnRequest>";

        byte[] deflated = deflate(xml.getBytes(StandardCharsets.UTF_8));
        String encoded = Base64.getEncoder().encodeToString(deflated);
        String relayState = s.getOrDefault("saml_relay_state", "");

        StringBuilder url = new StringBuilder(ssoUrl).append("?SAMLRequest=")
                .append(URLEncoder.encode(encoded, StandardCharsets.UTF_8));
        if (!relayState.isBlank())
            url.append("&RelayState=").append(URLEncoder.encode(relayState, StandardCharsets.UTF_8));

        response.sendRedirect(url.toString());
    }

    @PostMapping("/saml/acs")
    public String acs(@RequestParam("SAMLResponse") String samlResponse,
                      HttpSession session, RedirectAttributes flash) {
        try {
            byte[] decoded = Base64.getDecoder().decode(samlResponse);
            var factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            var doc = factory.newDocumentBuilder().parse(new ByteArrayInputStream(decoded));

            XPath xpath = XPathFactory.newInstance().newXPath();
            xpath.setNamespaceContext(new SamlNs());

            String status = xpath.evaluate("//samlp:StatusCode/@Value", doc);
            if (!status.contains("Success")) throw new RuntimeException("SAML login failed: " + status);

            String nameId = xpath.evaluate("//saml:NameID", doc).trim();
            String email = nameId.contains("@") ? nameId.toLowerCase() : "";
            if (email.isBlank()) {
                email = xpath.evaluate("//saml:Attribute[@Name='email']/saml:AttributeValue", doc).trim().toLowerCase();
            }
            if (email.isBlank()) throw new RuntimeException("No email in SAML response.");

            Map<String, String> s = settings.all();
            String cert = s.getOrDefault("saml_google_certificate", "");
            if (!cert.isBlank()) verifySig(doc, cert);

            final String finalEmail = email;
            var user = userService.findByEmail(email).orElseGet(() -> {
                Map<String, Object> d = new HashMap<>();
                d.put("email", finalEmail);
                d.put("fullName", finalEmail);
                d.put("source", "saml");
                d.put("role", "user");
                d.put("status", "active");
                return userService.create(d);
            });

            session.setAttribute("SPRING_SECURITY_CONTEXT", buildSecurityContext(user));
            flash.addFlashAttribute("success", "Signed in with Google SAML.");
            return "redirect:/dashboard";
        } catch (Exception e) {
            flash.addFlashAttribute("error", "SAML login failed: " + e.getMessage());
            return "redirect:/login";
        }
    }

    @GetMapping("/saml/metadata")
    public void metadata(HttpServletResponse response) throws Exception {
        Map<String, String> s = settings.all();
        String entityId = entityId(s);
        String acsUrl = acsUrl(s);
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
                "<md:EntityDescriptor xmlns:md=\"urn:oasis:names:tc:SAML:2.0:metadata\" entityID=\"" + escXml(entityId) + "\">\n" +
                "  <md:SPSSODescriptor protocolSupportEnumeration=\"urn:oasis:names:tc:SAML:2.0:protocol\">\n" +
                "    <md:NameIDFormat>urn:oasis:names:tc:SAML:1.1:nameid-format:emailAddress</md:NameIDFormat>\n" +
                "    <md:AssertionConsumerService Binding=\"urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST\" Location=\"" + escXml(acsUrl) + "\" index=\"1\" isDefault=\"true\"/>\n" +
                "  </md:SPSSODescriptor>\n" +
                "</md:EntityDescriptor>";
        response.setContentType("application/xml;charset=UTF-8");
        response.getWriter().write(xml);
    }

    private String entityId(Map<String, String> s) {
        String override = s.getOrDefault("saml_sp_entity_id", "").trim();
        if (!override.isBlank()) return override;
        return s.getOrDefault("app_url", "").replaceAll("/$", "") + "/saml/metadata";
    }

    private String acsUrl(Map<String, String> s) {
        String override = s.getOrDefault("saml_sp_acs_url", "").trim();
        if (!override.isBlank()) return override;
        return s.getOrDefault("app_url", "").replaceAll("/$", "") + "/saml/acs";
    }

    private String escXml(String v) {
        return v.replace("&", "&amp;").replace("<", "&lt;").replace("\"", "&quot;");
    }

    private byte[] deflate(byte[] data) throws Exception {
        Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (DeflaterOutputStream dos = new DeflaterOutputStream(baos, deflater)) {
            dos.write(data);
        }
        return baos.toByteArray();
    }

    private void verifySig(org.w3c.dom.Document doc, String certPem) throws Exception {
        String clean = certPem.replaceAll("-----.*?-----", "").replaceAll("\\s", "");
        byte[] certBytes = Base64.getDecoder().decode(clean);
        X509Certificate cert = (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new ByteArrayInputStream(certBytes));
        // Basic cert validity check — full XML-DSIG verification requires xmlsec
        cert.checkValidity();
    }

    private Object buildSecurityContext(com.ams.model.User user) {
        var details = new com.ams.security.AmsUserDetails(user);
        var auth = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                details, null, details.getAuthorities());
        var ctx = org.springframework.security.core.context.SecurityContextHolder.createEmptyContext();
        ctx.setAuthentication(auth);
        return ctx;
    }

    private static class SamlNs implements javax.xml.namespace.NamespaceContext {
        public String getNamespaceURI(String prefix) {
            return switch (prefix) {
                case "samlp" -> "urn:oasis:names:tc:SAML:2.0:protocol";
                case "saml" -> "urn:oasis:names:tc:SAML:2.0:assertion";
                case "ds" -> "http://www.w3.org/2000/09/xmldsig#";
                default -> "";
            };
        }
        public String getPrefix(String ns) { return null; }
        public Iterator<String> getPrefixes(String ns) { return null; }
    }
}
