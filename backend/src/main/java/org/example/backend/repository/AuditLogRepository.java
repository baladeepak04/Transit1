package org.example.backend.repository;

import org.example.backend.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    List<AuditLog> findTop30ByOrderByCreatedAtDescAuditIdDesc();

    List<AuditLog> findByEntityTypeAndEntityIdOrderByCreatedAtDescAuditIdDesc(String entityType, Long entityId);
}

