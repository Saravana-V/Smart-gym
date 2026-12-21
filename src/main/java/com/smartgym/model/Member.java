package com.smartgym.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDate;

/** Collection: members. Fields are public to keep the code beginner-friendly. */
@Document(collection = "members")
public class Member {
    @Id
    public String id;
    public String name;
    public String phone;
    public String email;
    public String gender;
    public LocalDate dateOfBirth;
    public String address;
    public String emergencyContact;
    public LocalDate joinDate;
    public boolean active = true;
    public String trainerId;
    public String notes;
    /** Soft deletion preserves historical memberships and other records. */
    public boolean deleted;
    public boolean whatsappOptIn;
}
