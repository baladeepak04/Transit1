package org.example.backend.controller;

import lombok.RequiredArgsConstructor;
import org.example.backend.entity.AuditLog;
import org.example.backend.service.AuditLogService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/audit-logs")
@RequiredArgsConstructor
public class AuditLogController {

    private final AuditLogService auditLogService;

    @GetMapping
    public List<AuditLog> getLogs(
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) Long entityId
    ) {
        if (entityType != null && !entityType.isBlank() && entityId != null) {
            return auditLogService.logsForEntity(entityType.trim().toUpperCase(), entityId);
        }
        return auditLogService.recentLogs();
    }
}

