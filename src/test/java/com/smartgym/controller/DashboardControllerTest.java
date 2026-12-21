package com.smartgym.controller;

import com.smartgym.model.Payment;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DashboardControllerTest {
    @Test
    void includesNewPaidPaymentsInCurrentMonthRevenue() {
        LocalDate today = LocalDate.of(2026, 12, 21);
        Payment old = paid("2700.00", LocalDate.of(2026, 12, 20));
        Payment newest = paid("123.45", today);
        Payment previousMonth = paid("500.00", LocalDate.of(2026, 11, 30));

        assertEquals(new BigDecimal("2823.45"),
                DashboardController.monthlyRevenue(List.of(old, newest, previousMonth), today));
    }

    private Payment paid(String amount, LocalDate date) {
        Payment payment = new Payment();
        payment.status = Payment.PAID;
        payment.amount = new BigDecimal(amount);
        payment.paidDate = date;
        return payment;
    }
}
