package com.smartgym.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Document(collection = "admin_users")
public class AdminUser {
    @Id
    public String id;

    @Indexed(unique = true)
    public String username;

    @JsonIgnore
    public String passwordHash;

    public String role = "ADMIN";
    public boolean enabled = true;
    public LocalDateTime createdAt;
}
