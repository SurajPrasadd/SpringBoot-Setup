package com.sitarabeads.backend.repository;

import com.sitarabeads.backend.entity.BulkImportJob;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface BulkImportJobRepository extends JpaRepository<BulkImportJob, UUID> {

    @Modifying
    @Query("""
            UPDATE BulkImportJob j
            SET j.processedRows = j.processedRows + :processed,
                j.successRows = j.successRows + :success,
                j.failedRows = j.failedRows + :failed
            WHERE j.id = :id
            """)
    int incrementCounts(
            @Param("id") UUID id,
            @Param("processed") long processed,
            @Param("success") long success,
            @Param("failed") long failed
    );
}
