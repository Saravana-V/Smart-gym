package com.smartgym.controller;

import com.smartgym.config.GymClock;
import com.smartgym.model.Attendance;
import com.smartgym.service.AttendanceService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/attendance")
public class AttendanceController {
    private final AttendanceService service;
    private final GymClock clock;

    public AttendanceController(AttendanceService service, GymClock clock) {
        this.service = service;
        this.clock = clock;
    }

    /** Body: {"memberId": "..."} */
    @PostMapping("/check-in")
    public Attendance checkIn(@RequestBody Map<String, String> body) {
        return service.checkIn(body.get("memberId"));
    }

    /** Body: {"memberId": "..."} */
    @PostMapping("/check-out")
    public Attendance checkOut(@RequestBody Map<String, String> body) {
        return service.checkOut(body.get("memberId"));
    }

    /** Daily attendance report. ?date=2026-12-20 (defaults to today). */
    @GetMapping
    public List<Attendance> byDate(@RequestParam(required = false)
                                   @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return service.forDate(date != null ? date : clock.today());
    }

    @GetMapping("/member/{memberId}")
    public List<Attendance> byMember(@PathVariable String memberId) {
        return service.forMember(memberId);
    }
}
