package com.ams.repository;

import com.ams.model.ProvisioningJob;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ProvisioningJobRepository extends JpaRepository<ProvisioningJob, String> {

    @Query("SELECT j FROM ProvisioningJob j ORDER BY j.createdAt DESC LIMIT :limit")
    List<ProvisioningJob> findRecent(@Param("limit") int limit);

    @Query("SELECT j FROM ProvisioningJob j WHERE j.status IN ('pending','failed') AND j.attempts < j.maxAttempts ORDER BY j.createdAt ASC LIMIT :limit")
    List<ProvisioningJob> findNextPending(@Param("limit") int limit);

    long countByStatus(String status);
}
