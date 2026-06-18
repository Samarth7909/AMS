package com.ams.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "provisioning_links",
    uniqueConstraints = @UniqueConstraint(columnNames = {"provider", "user_id"}))
@Data
@NoArgsConstructor
public class ProvisioningLink {

    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false, length = 40)
    private String provider;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "remote_id", length = 191)
    private String remoteId;

    @Column(name = "remote_email", length = 191)
    private String remoteEmail;

    @Column(name = "remote_status", length = 40)
    private String remoteStatus;

    @Column(name = "last_operation", length = 40)
    private String lastOperation;

    @Column(name = "last_result", length = 20)
    private String lastResult;

    @Column(name = "last_error", columnDefinition = "TEXT")
    private String lastError;

    @Column(name = "last_synced_at")
    private LocalDateTime lastSyncedAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        if (id == null) id = java.util.UUID.randomUUID().toString();
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (updatedAt == null) updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
