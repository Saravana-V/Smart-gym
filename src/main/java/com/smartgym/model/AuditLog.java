package com.smartgym.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Document(collection = "audit_logs")
public class AuditLog {
    @Id
    public String id;
    public LocalDateTime timestamp;
    public String username;
    public String action;
    public String entityType;
    public String entityId;
    public String details;
}
