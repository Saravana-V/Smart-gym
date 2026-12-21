package com.smartgym.controller;

import com.smartgym.config.GymClock;
import com.smartgym.dto.MemberView;
import com.smartgym.model.Attendance;
import com.smartgym.model.Member;
import com.smartgym.model.Payment;
import com.smartgym.repository.AttendanceRepository;
import com.smartgym.repository.MemberRepository;
import com.smartgym.repository.PaymentRepository;
import com.smartgym.service.MemberService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Month;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

@RestController
@RequestMapping("/api/reports")
public class ReportController {
    private final PaymentRepository payments;
    private final AttendanceRepository attendance;
    private final MemberRepository members;
    private final MemberService memberService;
    private final GymClock clock;

    public ReportController(PaymentRepository payments, AttendanceRepository attendance,
                            MemberRepository members, MemberService memberService, GymClock clock) {
        this.payments = payments;
        this.attendance = attendance;
        this.members = members;
        this.memberService = memberService;
        this.clock = clock;
    }

    /** Revenue per month of a year (PAID payments only). */
    @GetMapping("/revenue")
    public Map<String, Object> revenue(@RequestParam(required = false) Integer year) {
        int y = year != null ? year : clock.today().getYear();
        BigDecimal[] totals = new BigDecimal[12];
        for (int i = 0; i < totals.length; i++) totals[i] = BigDecimal.ZERO;
        int[] counts = new int[12];
        for (Payment p : payments.findByStatusAndPaidDateBetween(Payment.PAID, LocalDate.of(y, 1, 1), LocalDate.of(y, 12, 31))) {
            int i = p.paidDate.getMonthValue() - 1;
            totals[i] = totals[i].add(p.amount);
            counts[i]++;
        }
        List<Map<String, Object>> months = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (int i = 0; i < 12; i++) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("month", Month.of(i + 1).getDisplayName(TextStyle.SHORT, Locale.ENGLISH));
            row.put("revenue", totals[i]);
            row.put("payments", counts[i]);
            months.add(row);
            total = total.add(totals[i]);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("year", y);
        out.put("total", total);
        out.put("months", months);
        return out;
    }

    /** Check-ins per day between two dates (default: last 30 days). */
    @GetMapping("/attendance")
    public Map<String, Object> attendanceReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate end = to != null ? to : clock.today();
        LocalDate begin = from != null ? from : end.minusDays(29);
        Map<LocalDate, Integer> perDay = new TreeMap<>();
        for (LocalDate d = begin; !d.isAfter(end); d = d.plusDays(1)) perDay.put(d, 0);
        List<Attendance> rows = attendance.findByDateBetween(begin, end);
        for (Attendance a : rows) perDay.merge(a.date, 1, Integer::sum);

        List<Map<String, Object>> days = new ArrayList<>();
        perDay.forEach((d, c) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("date", d);
            row.put("checkIns", c);
            days.add(row);
        });
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("from", begin);
        out.put("to", end);
        out.put("totalVisits", rows.size());
        out.put("days", days);
        return out;
    }

    /** New members per month of a year, plus the running total. */
    @GetMapping("/membership-growth")
    public Map<String, Object> growth(@RequestParam(required = false) Integer year) {
        int y = year != null ? year : clock.today().getYear();
        int[] joined = new int[12];
        int before = 0;
        for (Member m : members.findAll()) {
            if (m.joinDate == null) continue;
            if (m.joinDate.getYear() < y) before++;
            else if (m.joinDate.getYear() == y) joined[m.joinDate.getMonthValue() - 1]++;
        }
        List<Map<String, Object>> months = new ArrayList<>();
        int running = before;
        for (int i = 0; i < 12; i++) {
            running += joined[i];
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("month", Month.of(i + 1).getDisplayName(TextStyle.SHORT, Locale.ENGLISH));
            row.put("newMembers", joined[i]);
            row.put("totalMembers", running);
            months.add(row);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("year", y);
        out.put("months", months);
        return out;
    }

    /** Members whose membership has expired and not been renewed. */
    @GetMapping("/expired")
    public List<MemberView> expired() {
        return memberService.listViews().stream()
                .filter(v -> "EXPIRED".equals(v.status))
                .sorted((a, b) -> b.expiryDate.compareTo(a.expiryDate))
                .toList();
    }
}
