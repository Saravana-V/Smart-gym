package com.smartgym.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Collection: payments. PAID rows are money received, PENDING rows are fees still owed. */
@Document(collection = "payments")
public class Payment {
    public static final String PAID = "PAID";
    public static final String PENDING = "PENDING";

    @Id
    public String id;
    @Indexed
    public String memberId;
    public String memberName;
    public String membershipId;
    public BigDecimal amount;
    public String status = PAID;
    /** CASH, UPI, CARD, BANK_TRANSFER */
    public String method;
    public String receiptNo;
    public LocalDate dueDate;
    public LocalDate paidDate;
    public LocalDate createdDate;
    public String note;
    public String parentPaymentId;
    public Integer instalmentNo;
}
