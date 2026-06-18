package com.ams.service;

import com.ams.model.User;
import com.ams.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class InstallService {

    private final SettingService settingService;
    private final UserRepository userRepo;
    private final PasswordEncoder passwordEncoder;
    private final Environment env;

    public boolean isInstalled() {
        return "true".equalsIgnoreCase(env.getProperty("ams.installed", "false"));
    }

    @Transactional
    public void install(Map<String, String> form) throws Exception {
        String driver = form.getOrDefault("dbDriver", "mysql");
        String appName = form.getOrDefault("appName", "AMS").trim();
        String orgName = form.getOrDefault("organizationName", "School of Interns").trim();
        String appUrl = form.getOrDefault("appUrl", "").trim().replaceAll("/$", "");
        String adminName = form.getOrDefault("adminName", "").trim();
        String adminEmail = form.getOrDefault("adminEmail", "").trim().toLowerCase();
        String adminPassword = form.getOrDefault("adminPassword", "");

        // Write application.properties
        StringBuilder props = new StringBuilder();
        props.append("ams.installed=true\n");
        props.append("ams.app.name=").append(appName).append("\n");
        props.append("ams.app.organization=").append(orgName).append("\n");
        props.append("ams.app.url=").append(appUrl).append("\n");
        props.append("ams.app.key=").append(UUID.randomUUID().toString().replace("-", "")).append("\n");
        props.append("ams.app.version=2.5.0\n");

        if ("sqlite".equals(driver)) {
            String dbPath = form.getOrDefault("sqlitePath", "./storage/ams.db").trim();
            props.append("spring.datasource.url=jdbc:sqlite:").append(dbPath).append("\n");
            props.append("spring.datasource.driver-class-name=org.sqlite.JDBC\n");
            props.append("spring.jpa.database-platform=org.hibernate.community.dialect.SQLiteDialect\n");
        } else {
            String host = form.getOrDefault("dbHost", "127.0.0.1").trim();
            String port = form.getOrDefault("dbPort", "3306").trim();
            String dbName = form.getOrDefault("dbName", "").trim();
            String dbUser = form.getOrDefault("dbUser", "").trim();
            String dbPass = form.getOrDefault("dbPassword", "");
            props.append("spring.datasource.url=jdbc:mysql://").append(host).append(":").append(port).append("/").append(dbName).append("?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC\n");
            props.append("spring.datasource.username=").append(dbUser).append("\n");
            props.append("spring.datasource.password=").append(dbPass).append("\n");
            props.append("spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver\n");
            props.append("spring.jpa.database-platform=org.hibernate.dialect.MySQLDialect\n");
        }

        props.append("spring.jpa.hibernate.ddl-auto=update\n");
        props.append("spring.jpa.show-sql=false\n");
        props.append("server.port=8080\n");
        props.append("spring.thymeleaf.cache=false\n");
        props.append("spring.servlet.multipart.max-file-size=64MB\n");
        props.append("spring.servlet.multipart.max-request-size=64MB\n");

        Path configPath = Path.of("config/application.properties");
        Files.createDirectories(configPath.getParent());
        Files.writeString(configPath, props.toString());

        // Create super-admin user
        User admin = new User();
        admin.setFullName(adminName);
        admin.setEmail(adminEmail);
        admin.setRole("super-admin");
        admin.setStatus("active");
        admin.setSource("local");
        admin.setPasswordHash(passwordEncoder.encode(adminPassword));
        admin.setCreatedAt(LocalDateTime.now());
        admin.setUpdatedAt(LocalDateTime.now());
        admin.setUuid(UUID.randomUUID().toString().replace("-", ""));
        userRepo.save(admin);

        // Seed settings
        settingService.set("app_name", appName);
        settingService.set("organization_name", orgName);
        settingService.set("app_url", appUrl);
        settingService.set("inbound_webhook_secret", UUID.randomUUID().toString().replace("-", ""));
        settingService.set("update_manifest_url", "");
        settingService.set("saml_enabled", "0");
        settingService.set("saml_google_entity_id", "");
        settingService.set("saml_google_sso_url", "");
        settingService.set("saml_google_certificate", "");
        settingService.set("saml_sp_entity_id", "");
        settingService.set("saml_sp_acs_url", "");
        settingService.set("saml_relay_state", "");
        settingService.set("saml_nameid_format", "");
        settingService.set("app_key", UUID.randomUUID().toString().replace("-", ""));
    }
}
