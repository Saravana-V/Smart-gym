package com.smartgym.service;

import com.smartgym.config.GymClock;
import com.smartgym.dto.MemberView;
import com.smartgym.model.Attendance;
import com.smartgym.model.Member;
import com.smartgym.repository.AttendanceRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;

@Service
public class AttendanceService {
    private final AttendanceRepository attendance;
    private final MemberService memberService;
    private final GymClock clock;

    public AttendanceService(AttendanceRepository attendance, MemberService memberService, GymClock clock) {
        this.attendance = attendance;
        this.memberService = memberService;
        this.clock = clock;
    }

    public Attendance checkIn(String memberId) {
        Member m = memberService.find(memberId);
        if (!m.active) throw bad(m.name + " is deactivated");
        MemberView view = memberService.view(memberId);
        if (!"ACTIVE".equals(view.status)) {
            throw bad(m.name + " has no active membership (status: " + view.status + "). Please renew first.");
        }
        LocalDate today = clock.today();
        for (Attendance a : attendance.findByMemberIdAndDate(memberId, today)) {
            if (a.checkOut == null) throw bad(m.name + " is already checked in");
        }
        Attendance a = new Attendance();
        a.memberId = m.id;
        a.memberName = m.name;
        a.date = today;
        a.checkIn = clock.now();
        return attendance.save(a);
    }

    public Attendance checkOut(String memberId) {
        LocalDate today = clock.today();
        for (Attendance a : attendance.findByMemberIdAndDate(memberId, today)) {
            if (a.checkOut == null) {
                a.checkOut = clock.now();
                return attendance.save(a);
            }
        }
        throw bad("This member is not checked in right now");
    }

    public List<Attendance> forDate(LocalDate date) {
        return attendance.findByDate(date).stream()
                .sorted((a, b) -> b.checkIn.compareTo(a.checkIn)).toList();
    }

    public List<Attendance> forMember(String memberId) {
        return attendance.findByMemberIdOrderByCheckInDesc(memberId);
    }

    private ResponseStatusException bad(String msg) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, msg);
    }
}
