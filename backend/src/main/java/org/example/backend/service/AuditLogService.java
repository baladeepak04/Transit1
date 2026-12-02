package org.example.backend.service;

import lombok.RequiredArgsConstructor;
import org.example.backend.entity.AuditLog;
import org.example.backend.entity.User;
import org.example.backend.repository.AuditLogRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    @Transactional
    public AuditLog record(String action, String entityType, Long entityId, String summary) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String email = "system@transitops.io";
        if (auth != null && auth.isAuthenticated()) {
            if (auth.getPrincipal() instanceof User u && u.getEmail() != null) {
                email = u.getEmail();
            } else if (auth.getName() != null) {
                email = auth.getName();
            }
        }
        String role = (auth != null && auth.getAuthorities() != null)
                ? auth.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .map(r -> r.startsWith("ROLE_") ? r.substring(5) : r)
                    .findFirst()
                    .orElse("SYSTEM")
                : "SYSTEM";

        AuditLog entry = AuditLog.builder()
                .action(action)
                .entityType(entityType)
                .entityId(entityId)
                .summary(summary)
                .actorEmail(email)
                .actorRole(role)
                .createdAt(LocalDateTime.now())
                .build();
        return auditLogRepository.save(entry);
    }

    @Transactional(readOnly = true)
    public List<AuditLog> recentLogs() {
        return auditLogRepository.findTop30ByOrderByCreatedAtDescAuditIdDesc();
    }

    @Transactional(readOnly = true)
    public List<AuditLog> logsForEntity(String entityType, Long entityId) {
        return auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDescAuditIdDesc(entityType, entityId);
    }
}
