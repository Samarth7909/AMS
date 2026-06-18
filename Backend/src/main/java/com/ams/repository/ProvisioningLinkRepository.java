package com.ams.repository;

import com.ams.model.ProvisioningLink;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProvisioningLinkRepository extends JpaRepository<ProvisioningLink, String> {

    Optional<ProvisioningLink> findByProviderAndUserId(String provider, Long userId);

    List<ProvisioningLink> findByUserId(Long userId);

    @Query("SELECT l FROM ProvisioningLink l ORDER BY l.updatedAt DESC LIMIT :limit")
    List<ProvisioningLink> findRecent(@Param("limit") int limit);

    @Query("SELECT COUNT(l) FROM ProvisioningLink l WHERE l.lastResult = 'succeeded'")
    long countHealthy();
}
