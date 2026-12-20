package com.smartgym.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Collection: attendance. One row per visit. */
@Document(collection = "attendance")
public class Attendance {
    @Id
    public String id;
    @Indexed
    public String memberId;
    public String memberName;
    @Indexed
    public LocalDate date;
    public LocalDateTime checkIn;
    public LocalDateTime checkOut;
}
