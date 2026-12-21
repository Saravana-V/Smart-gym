package com.smartgym.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;

/** Collection: membership_plans (monthly, quarterly, yearly, or any custom plan). */
@Document(collection = "membership_plans")
public class MembershipPlan {
    @Id
    public String id;
    public String name;
    /** Number of months the plan lasts: 1 = monthly, 3 = quarterly, 12 = yearly. */
    public int durationMonths;
    public BigDecimal price;
    public String description;
    public boolean active = true;
}
