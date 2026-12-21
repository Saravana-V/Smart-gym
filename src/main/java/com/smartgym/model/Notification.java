package com.smartgym.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Collection: notifications.
 * A notification is created as PENDING when a membership is bought/renewed, with the date it
 * should go out. The daily scheduler turns it into SENT (visible in-app, plus WhatsApp if enabled).
 * If the member renews first, pending ones are marked CANCELLED.
 */
@Document(collection = "notifications")
public class Notification {
    public static final String MEMBER = "MEMBER";
    public static final String MANAGER = "MANAGER";

    public static final String T_MINUS_2 = "T_MINUS_2";
    public static final String EXPIRY_DAY = "EXPIRY_DAY";
    public static final String EXPIRED = "EXPIRED";
    public static final String FOLLOW_UP = "FOLLOW_UP";

    public static final String PENDING = "PENDING";
    public static final String SENT = "SENT";
    public static final String CANCELLED = "CANCELLED";

    @Id
    public String id;
    /** MEMBER or MANAGER */
    public String recipientType;
    @Indexed
    public String memberId;
    public String memberName;
    @Indexed
    public String membershipId;
    public String type;
    public String title;
    public String message;
    @Indexed
    public LocalDate scheduledDate;
    public String status = PENDING;
    public boolean read = false;
    /** NOT_SENT, SENT, FAILED, SKIPPED (WhatsApp delivery result). */
    public String whatsappStatus = "NOT_SENT";
    public LocalDateTime createdAt;
    public LocalDateTime sentAt;
    public int retryCount;
    public LocalDate nextRetryDate;
}
