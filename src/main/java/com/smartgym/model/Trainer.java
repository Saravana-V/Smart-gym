package com.smartgym.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.ArrayList;
import java.util.List;

/** Collection: trainers. */
@Document(collection = "trainers")
public class Trainer {
    @Id
    public String id;
    public String name;
    public String phone;
    public String email;
    public String specialization;
    public String bio;
    /** Free-text shifts, e.g. "Mon-Fri 6:00-10:00". */
    public List<String> schedule = new ArrayList<>();
    public boolean active = true;
}
