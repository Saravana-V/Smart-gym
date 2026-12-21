package com.smartgym.service;

import com.smartgym.config.GymClock;
import com.smartgym.model.Member;
import com.smartgym.model.Membership;
import com.smartgym.model.Payment;
import com.smartgym.repository.MemberRepository;
import com.smartgym.repository.PaymentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Random;
import java.util.Set;

@Service
public class PaymentService {
    private static final Set<String> METHODS = Set.of("CASH", "UPI", "CARD", "BANK_TRANSFER");
    private static final Random RANDOM = new Random();

    private final PaymentRepository payments;
    private final MemberRepository members;
    private final GymClock clock;

    public PaymentService(PaymentRepository payments, MemberRepository members, GymClock clock) {
        this.payments = payments;
        this.members = members;
        this.clock = clock;
    }

    /** Called when a plan is bought: records what was paid, and what is still owed as PENDING. */
    public void recordForMembership(Member member, Membership ms, BigDecimal paid, String method, String note) {
        LocalDate today = clock.today();
        BigDecimal balance = money(ms.price.subtract(paid));
        if (paid.compareTo(BigDecimal.ZERO) > 0) {
            Payment p = base(member, ms.id, today);
            p.amount = money(paid);
            p.status = Payment.PAID;
            p.method = cleanMethod(method);
            p.paidDate = today;
            p.receiptNo = newReceiptNo(today);
            p.note = note != null ? note : ms.planName + " membership";
            payments.save(p);
        }
        if (balance.compareTo(BigDecimal.ZERO) > 0) {
            Payment p = base(member, ms.id, today);
            p.amount = balance;
            p.status = Payment.PENDING;
            p.dueDate = today.plusDays(7);
            p.note = "Balance for " + ms.planName + " membership";
            payments.save(p);
        }
    }

    /** Ad-hoc payment (for example a locker fee or a personal training session). */
    public Payment create(Payment in) {
        if (in.memberId == null) throw bad("memberId is required");
        Member m = members.findById(in.memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Member not found"));
        if (in.amount == null || in.amount.compareTo(BigDecimal.ZERO) <= 0)
            throw bad("Amount must be greater than zero");
        LocalDate today = clock.today();
        Payment p = base(m, in.membershipId, today);
        p.amount = money(in.amount);
        p.note = in.note;
        if (Payment.PENDING.equals(in.status)) {
            p.status = Payment.PENDING;
            p.dueDate = in.dueDate != null ? in.dueDate : today.plusDays(7);
        } else {
            p.status = Payment.PAID;
            p.method = cleanMethod(in.method);
            p.paidDate = today;
            p.receiptNo = newReceiptNo(today);
        }
        return payments.save(p);
    }

    /** Marks a pending fee as paid and issues a receipt number. */
    public Payment markPaid(String id, String method) {
        return markPaid(id, method, null);
    }

    /** Applies a full or partial instalment. Partial instalments create a PAID receipt record. */
    public Payment markPaid(String id, String method, BigDecimal amount) {
        Payment p = payments.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
        if (Payment.PAID.equals(p.status)) throw bad("This payment is already paid");
        BigDecimal paidAmount = amount == null ? p.amount : money(amount);
        if (paidAmount.compareTo(BigDecimal.ZERO) <= 0 || paidAmount.compareTo(p.amount) > 0)
            throw bad("Instalment amount must be greater than zero and not exceed the pending balance");
        LocalDate today = clock.today();
        if (paidAmount.compareTo(p.amount) < 0) {
            BigDecimal remaining = money(p.amount.subtract(paidAmount));
            p.amount = remaining;
            payments.save(p);

            Payment instalment = base(members.findById(p.memberId).orElseThrow(() ->
                            new ResponseStatusException(HttpStatus.NOT_FOUND, "Member not found")),
                    p.membershipId, today);
            instalment.amount = paidAmount;
            instalment.status = Payment.PAID;
            instalment.method = cleanMethod(method);
            instalment.paidDate = today;
            instalment.receiptNo = newReceiptNo(today);
            instalment.note = "Partial payment for " + p.note;
            instalment.parentPaymentId = p.id;
            return payments.save(instalment);
        }
        p.status = Payment.PAID;
        p.method = cleanMethod(method);
        p.paidDate = today;
        p.receiptNo = newReceiptNo(today);
        return payments.save(p);
    }

    public List<Payment> list(String memberId, String status) {
        List<Payment> all;
        if (memberId != null && !memberId.isBlank()) all = payments.findByMemberIdOrderByCreatedDateDesc(memberId);
        else all = payments.findAll();
        return all.stream()
                .filter(p -> status == null || status.isBlank() || status.equalsIgnoreCase(p.status))
                .sorted((a, b) -> b.createdDate.compareTo(a.createdDate))
                .toList();
    }

    private Payment base(Member m, String membershipId, LocalDate today) {
        Payment p = new Payment();
        p.memberId = m.id;
        p.memberName = m.name;
        p.membershipId = membershipId;
        p.createdDate = today;
        return p;
    }

    private String cleanMethod(String method) {
        if (method == null || method.isBlank()) return "CASH";
        String m = method.trim().toUpperCase();
        if (!METHODS.contains(m)) throw bad("Payment method must be one of " + METHODS);
        return m;
    }

    private String newReceiptNo(LocalDate date) {
        String receipt;
        do {
            receipt = "RCPT-" + date.format(DateTimeFormatter.BASIC_ISO_DATE) + "-" + (1000 + RANDOM.nextInt(9000));
        } while (payments.existsByReceiptNo(receipt));
        return receipt;
    }

    static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private ResponseStatusException bad(String msg) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, msg);
    }
}
