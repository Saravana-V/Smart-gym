package com.smartgym.controller;

import com.smartgym.config.GymClock;
import com.smartgym.dto.MemberView;
import com.smartgym.model.Notification;
import com.smartgym.model.Payment;
import com.smartgym.repository.AttendanceRepository;
import com.smartgym.repository.NotificationRepository;
import com.smartgym.repository.PaymentRepository;
import com.smartgym.service.MemberService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {
    private static final int EXPIRING_SOON_DAYS = 7;

    private final MemberService memberService;
    private final PaymentRepository payments;
    private final AttendanceRepository attendance;
    private final NotificationRepository notifications;
    private final GymClock clock;

    public DashboardController(MemberService memberService, PaymentRepository payments,
                               AttendanceRepository attendance, NotificationRepository notifications, GymClock clock) {
        this.memberService = memberService;
        this.payments = payments;
        this.attendance = attendance;
        this.notifications = notifications;
        this.clock = clock;
    }

    @GetMapping
    public Map<String, Object> dashboard() {
        LocalDate today = clock.today();
        List<MemberView> views = memberService.listViews();

        long totalMembers = views.stream().filter(v -> v.member.active).count();
        long activeMemberships = views.stream().filter(v -> v.member.active && "ACTIVE".equals(v.status)).count();
        long expiredMemberships = views.stream().filter(v -> v.member.active && "EXPIRED".equals(v.status)).count();
        List<MemberView> expiringSoon = views.stream()
                .filter(v -> v.member.active && "ACTIVE".equals(v.status) && v.daysLeft != null && v.daysLeft <= EXPIRING_SOON_DAYS)
                .sorted((a, b) -> a.expiryDate.compareTo(b.expiryDate))
                .toList();

        LocalDate monthStart = today.withDayOfMonth(1);
        double monthlyRevenue = payments.findByStatusAndPaidDateBetween(Payment.PAID, monthStart, today)
                .stream().mapToDouble(p -> p.amount).sum();
        List<Payment> pending = payments.findByStatus(Payment.PENDING);
        double pendingAmount = pending.stream().mapToDouble(p -> p.amount).sum();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("today", today);
        out.put("totalMembers", totalMembers);
        out.put("activeMemberships", activeMemberships);
        out.put("expiredMemberships", expiredMemberships);
        out.put("monthlyRevenue", Math.round(monthlyRevenue * 100.0) / 100.0);
        out.put("pendingPaymentsCount", pending.size());
        out.put("pendingPaymentsAmount", Math.round(pendingAmount * 100.0) / 100.0);
        out.put("expiringSoonDays", EXPIRING_SOON_DAYS);
        out.put("expiringSoon", expiringSoon);
        out.put("todayCheckIns", attendance.findByDate(today).size());
        out.put("unreadNotifications", notifications.countByStatusAndReadFalse(Notification.SENT));
        return out;
    }
}
