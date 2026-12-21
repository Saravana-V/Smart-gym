package com.smartgym.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Collection: memberships. One row per purchase/renewal of a plan by a member. */
@Document(collection = "memberships")
public class Membership {
    public static final String ACTIVE = "ACTIVE";
    public static final String EXPIRED = "EXPIRED";
    /** Replaced by a newer membership (renewal). */
    public static final String RENEWED = "RENEWED";
    public static final String CANCELLED = "CANCELLED";

    @Id
    public String id;
    @Indexed
    public String memberId;
    public String planId;
    public String planName;
    public LocalDate startDate;
    /** Last day the membership is valid (inclusive). */
    public LocalDate expiryDate;
    public String status = ACTIVE;
    public BigDecimal price;
    public String renewedFromId;
    public LocalDate createdDate;
}
