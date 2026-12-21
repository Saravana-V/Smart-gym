package com.smartgym.service;

import com.smartgym.model.AuditLog;
import com.smartgym.repository.AuditLogRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class AuditService {
    private final AuditLogRepository logs;

    public AuditService(AuditLogRepository logs) {
        this.logs = logs;
    }

    public void record(String action, String entityType, String entityId, String details) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        AuditLog log = new AuditLog();
        log.timestamp = LocalDateTime.now();
        log.username = authentication == null ? "system" : authentication.getName();
        log.action = action;
        log.entityType = entityType;
        log.entityId = entityId;
        log.details = details;
        logs.save(log);
    }
}
