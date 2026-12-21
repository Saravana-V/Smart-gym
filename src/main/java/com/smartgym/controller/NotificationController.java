package com.smartgym.controller;

import com.smartgym.config.GymClock;
import com.smartgym.model.Notification;
import com.smartgym.model.NotificationSettings;
import com.smartgym.repository.NotificationRepository;
import com.smartgym.repository.NotificationSettingsRepository;
import com.smartgym.service.NotificationService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class NotificationController {
    private final NotificationRepository notifications;
    private final NotificationSettingsRepository settingsRepo;
    private final NotificationService service;
    private final GymClock clock;

    public NotificationController(NotificationRepository notifications, NotificationSettingsRepository settingsRepo,
                                  NotificationService service, GymClock clock) {
        this.notifications = notifications;
        this.settingsRepo = settingsRepo;
        this.service = service;
        this.clock = clock;
    }

    /** In-app notifications that have gone out. Optional: ?recipientType=MANAGER|MEMBER or ?memberId=... */
    @GetMapping("/notifications")
    public List<Notification> list(@RequestParam(required = false) String recipientType,
                                   @RequestParam(required = false) String memberId) {
        List<Notification> list;
        if (memberId != null && !memberId.isBlank()) {
            list = notifications.findByStatusAndMemberIdOrderBySentAtDesc(Notification.SENT, memberId);
        } else if (recipientType != null && !recipientType.isBlank()) {
            list = notifications.findByStatusAndRecipientTypeOrderBySentAtDesc(Notification.SENT, recipientType.toUpperCase());
        } else {
            list = notifications.findByStatusOrderBySentAtDesc(Notification.SENT);
        }
        return list.size() > 200 ? list.subList(0, 200) : list;
    }

    @GetMapping("/notifications/unread-count")
    public Map<String, Long> unreadCount() {
        return Map.of("count", notifications.countByStatusAndReadFalse(Notification.SENT));
    }

    /** Scheduled but not yet sent (shows what the system will do next). */
    @GetMapping("/notifications/upcoming")
    public List<Notification> upcoming() {
        return notifications.findByStatusOrderByScheduledDateAsc(Notification.PENDING);
    }

    @PostMapping("/notifications/{id}/read")
    public Notification markRead(@PathVariable String id) {
        Notification n = notifications.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found"));
        n.read = true;
        return notifications.save(n);
    }

    @PostMapping("/notifications/read-all")
    public Map<String, Integer> markAllRead() {
        List<Notification> unread = notifications.findByStatusOrderBySentAtDesc(Notification.SENT)
                .stream().filter(n -> !n.read).toList();
        unread.forEach(n -> n.read = true);
        notifications.saveAll(unread);
        return Map.of("updated", unread.size());
    }

    /**
     * Runs the notification job now. Handy for testing: ?date=2026-12-23 pretends today is that date.
     * (Dates in the future will really send/expire things, so use with care.)
     */
    @PostMapping("/notifications/run")
    public Map<String, Object> runNow(@RequestParam(required = false)
                                      @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return service.processDue(date != null ? date : clock.today());
    }

    // ----- settings -----

    @GetMapping("/notification-settings")
    public NotificationSettings getSettings() {
        return service.settings();
    }

    @PutMapping("/notification-settings")
    public NotificationSettings updateSettings(@RequestBody NotificationSettings in) {
        NotificationSettings s = service.settings();
        if (in.gymName != null && !in.gymName.isBlank()) s.gymName = in.gymName.trim();
        s.managerPhone = in.managerPhone;
        s.whatsappEnabled = in.whatsappEnabled;
        if (in.reminderDaysBefore < 0 || in.followUpDaysAfter < 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Reminder days must be 0 or more and the follow-up must be at least 2 days after expiry");
        }
        s.reminderDaysBefore = in.reminderDaysBefore;
        s.followUpDaysAfter = in.followUpDaysAfter;
        s.notificationTime = in.notificationTime;
        s.gymAddress = in.gymAddress;
        s.gymPhone = in.gymPhone;
        s.logoUrl = in.logoUrl;
        return settingsRepo.save(s);
    }
}
