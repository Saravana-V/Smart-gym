package com.smartgym.service;

import com.smartgym.config.GymClock;
import com.smartgym.model.Member;
import com.smartgym.model.Membership;
import com.smartgym.model.MembershipPlan;
import com.smartgym.repository.MemberRepository;
import com.smartgym.repository.MembershipPlanRepository;
import com.smartgym.repository.MembershipRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
public class MembershipService {

    /** Body of POST /api/memberships (buy a plan or renew). */
    public static class PurchaseRequest {
        public String memberId;
        public String planId;
        /** Optional. Default: today, or the day after the current membership ends (renewal). */
        public LocalDate startDate;
        /** Optional. Default: the full plan price. Anything less leaves a PENDING balance. */
        public BigDecimal amountPaid;
        public String method;
        public String note;
    }

    private final MembershipRepository memberships;
    private final MembershipPlanRepository plans;
    private final MemberRepository members;
    private final PaymentService paymentService;
    private final NotificationService notificationService;
    private final GymClock clock;

    public MembershipService(MembershipRepository memberships, MembershipPlanRepository plans,
                             MemberRepository members, PaymentService paymentService,
                             NotificationService notificationService, GymClock clock) {
        this.memberships = memberships;
        this.plans = plans;
        this.members = members;
        this.paymentService = paymentService;
        this.notificationService = notificationService;
        this.clock = clock;
    }

    public Membership purchase(PurchaseRequest req) {
        if (req.memberId == null || req.planId == null) throw bad("memberId and planId are required");
        Member member = members.findById(req.memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Member not found"));
        if (!member.active) throw bad("This member is deactivated. Reactivate them first.");
        MembershipPlan plan = plans.findById(req.planId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Plan not found"));
        if (!plan.active) throw bad("This plan is no longer offered");

        LocalDate today = clock.today();
        List<Membership> running = memberships.findByMemberIdAndStatus(member.id, Membership.ACTIVE);

        // Renewing early: the new period starts right after the current one ends.
        LocalDate latestExpiry = null;
        Membership previous = null;
        for (Membership old : running) {
            if (!old.expiryDate.isBefore(today) && (latestExpiry == null || old.expiryDate.isAfter(latestExpiry))) {
                latestExpiry = old.expiryDate;
                previous = old;
            }
        }
        LocalDate start = req.startDate != null ? req.startDate
                : (latestExpiry != null ? latestExpiry.plusDays(1) : today);

        LocalDate expiry = start.plusMonths(plan.durationMonths).minusDays(1);
        for (Membership existing : memberships.findByMemberIdOrderByStartDateDesc(member.id)) {
            if (Membership.CANCELLED.equals(existing.status) || Membership.RENEWED.equals(existing.status)) continue;
            if (!start.isAfter(existing.expiryDate) && !expiry.isBefore(existing.startDate)) {
                throw bad("Membership period overlaps an existing membership (" +
                        existing.startDate + " to " + existing.expiryDate + ")");
            }
        }

        BigDecimal price = plan.price;
        BigDecimal paid = req.amountPaid != null ? req.amountPaid : price;
        if (paid.compareTo(BigDecimal.ZERO) < 0 || paid.compareTo(price) > 0)
            throw bad("Amount paid must be between 0 and the plan price (" + price + ")");

        Membership ms = new Membership();
        ms.memberId = member.id;
        ms.planId = plan.id;
        ms.planName = plan.name;
        ms.startDate = start;
        ms.expiryDate = expiry;
        ms.price = price;
        ms.status = Membership.ACTIVE;
        ms.renewedFromId = previous != null ? previous.id : null;
        ms.createdDate = today;
        ms = memberships.save(ms);

        // Older memberships are superseded; their reminders no longer apply.
        for (Membership old : running) {
            old.status = Membership.RENEWED;
            memberships.save(old);
        }
        notificationService.cancelPendingForMember(member.id, ms.id);

        paymentService.recordForMembership(member, ms, paid, req.method, req.note);
        notificationService.scheduleForMembership(member, ms);
        return ms;
    }

    public List<Membership> historyFor(String memberId) {
        return memberships.findByMemberIdOrderByStartDateDesc(memberId);
    }

    public Membership cancel(String id) {
        Membership ms = memberships.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Membership not found"));
        ms.status = Membership.CANCELLED;
        notificationService.cancelPendingForMembership(ms.id);
        return memberships.save(ms);
    }

    private ResponseStatusException bad(String msg) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, msg);
    }
}
