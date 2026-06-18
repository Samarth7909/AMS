package com.ams.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

@Entity
@Table(name = "users")
@Data
@NoArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String uuid;

    @Column(name = "external_id", length = 191)
    private String externalId;

    @Column(name = "employee_id", length = 120)
    private String employeeId;

    @Column(name = "full_name", nullable = false, length = 191)
    private String fullName;

    @Column(nullable = false, unique = true, length = 191)
    private String email;

    @Column(name = "personal_email", length = 191)
    private String personalEmail;

    @Column(length = 50)
    private String phone;

    @Column(length = 120)
    private String department;

    @Column(length = 120)
    private String title;

    @Column(nullable = false, length = 30)
    private String role = "user";

    @Column(nullable = false, length = 20)
    private String status = "active";

    @Column(name = "password_hash", length = 255)
    private String passwordHash;

    @Column(columnDefinition = "TEXT")
    private String metadata;

    @Column(nullable = false, length = 40)
    private String source = "local";

    @Column(name = "last_synced_at")
    private LocalDateTime lastSyncedAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (updatedAt == null) updatedAt = LocalDateTime.now();
        if (uuid == null) uuid = java.util.UUID.randomUUID().toString().replace("-", "");
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
