package com.smartgym.service;

import com.smartgym.config.GymClock;
import com.smartgym.model.Member;
import com.smartgym.model.Membership;
import com.smartgym.model.Notification;
import com.smartgym.model.NotificationSettings;
import com.smartgym.repository.MemberRepository;
import com.smartgym.repository.MembershipRepository;
import com.smartgym.repository.NotificationRepository;
import com.smartgym.repository.NotificationSettingsRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The membership expiry notification system.
 *
 * For a membership expiring on day E, four stages are scheduled for BOTH the member and the manager:
 *   T_MINUS_2  on E - 2   (reminder)
 *   EXPIRY_DAY on E       (expires today)
 *   EXPIRED    on E + 1   (membership is marked EXPIRED automatically)
 *   FOLLOW_UP  on E + 4   (one last renewal reminder)
 * When the member renews, every still-pending notification of that member is cancelled.
 */
@Service
public class NotificationService {
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private final NotificationRepository notifications;
    private final NotificationSettingsRepository settingsRepo;
    private final MembershipRepository memberships;
    private final MemberRepository members;
    private final WhatsAppService whatsApp;
    private final GymClock clock;

    public NotificationService(NotificationRepository notifications,
                               NotificationSettingsRepository settingsRepo,
                               MembershipRepository memberships,
                               MemberRepository members,
                               WhatsAppService whatsApp,
                               GymClock clock) {
        this.notifications = notifications;
        this.settingsRepo = settingsRepo;
        this.memberships = memberships;
        this.members = members;
        this.whatsApp = whatsApp;
        this.clock = clock;
    }

    public NotificationSettings settings() {
        return settingsRepo.findById(NotificationSettings.SINGLETON_ID)
                .orElseGet(() -> settingsRepo.save(new NotificationSettings()));
    }

    // ---------- scheduling ----------

    /** Creates the pending notifications for a new membership (called when a plan is bought/renewed). */
    public void scheduleForMembership(Member member, Membership ms) {
        NotificationSettings s = settings();
        LocalDate expiry = ms.expiryDate;
        for (String recipient : List.of(Notification.MEMBER, Notification.MANAGER)) {
            schedule(member, ms, recipient, Notification.T_MINUS_2, expiry.minusDays(s.reminderDaysBefore), s);
            schedule(member, ms, recipient, Notification.EXPIRY_DAY, expiry, s);
            schedule(member, ms, recipient, Notification.EXPIRED, expiry.plusDays(1), s);
            schedule(member, ms, recipient, Notification.FOLLOW_UP, expiry.plusDays(s.followUpDaysAfter), s);
        }
    }

    private void schedule(Member member, Membership ms, String recipient, String type, LocalDate date, NotificationSettings s) {
        Notification n = new Notification();
        n.recipientType = recipient;
        n.memberId = member.id;
        n.memberName = member.name;
        n.membershipId = ms.id;
        n.type = type;
        n.scheduledDate = date;
        n.title = title(type, recipient, member);
        n.message = message(type, recipient, member, ms, s);
        n.createdAt = clock.now();
        notifications.save(n);
    }

    /** Cancels every pending notification of a member except those of {@code keepMembershipId}. */
    public int cancelPendingForMember(String memberId, String keepMembershipId) {
        int count = 0;
        for (Notification n : notifications.findByMemberIdAndStatus(memberId, Notification.PENDING)) {
            if (keepMembershipId != null && keepMembershipId.equals(n.membershipId)) continue;
            n.status = Notification.CANCELLED;
            notifications.save(n);
            count++;
        }
        return count;
    }

    public void cancelPendingForMembership(String membershipId) {
        for (Notification n : notifications.findByMembershipIdAndStatus(membershipId, Notification.PENDING)) {
            n.status = Notification.CANCELLED;
            notifications.save(n);
        }
    }

    // ---------- the daily job ----------

    /** Runs every minute; settings.notificationTime determines whether this is the gym's run time. */
    @Scheduled(cron = "0 * * * * *", zone = "${gym.timezone:Asia/Kolkata}")
    public void dailyJob() {
        NotificationSettings s = settings();
        String configuredTime = s.notificationTime == null ? "09:00" : s.notificationTime.trim();
        String currentTime = clock.now().toLocalTime().withSecond(0).withNano(0).toString();
        if (currentTime.equals(configuredTime) || currentTime.equals(configuredTime + ":00")) {
            processDue(clock.today());
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void runOnStartup() {
        try {
            processDue(clock.today());
        } catch (Exception e) {
            log.warn("Startup notification run failed: {}", e.getMessage());
        }
    }

    /**
     * Sends everything that is due on or before {@code today}, marks memberships EXPIRED,
     * and cancels reminders that no longer make sense. Safe to run many times a day.
     */
    public Map<String, Object> processDue(LocalDate today) {
        int sent = 0;
        int cancelled = 0;
        int expired = 0;
        NotificationSettings s = settings();

        List<Notification> due = new ArrayList<>(
                notifications.findByStatusAndScheduledDateLessThanEqual(Notification.PENDING, today));
        due.sort((a, b) -> a.scheduledDate.compareTo(b.scheduledDate));

        for (Notification n : due) {
            Membership ms = memberships.findById(n.membershipId).orElse(null);
            boolean superseded = ms == null
                    || Membership.RENEWED.equals(ms.status)
                    || Membership.CANCELLED.equals(ms.status);
            boolean stale = ms != null
                    && (Notification.T_MINUS_2.equals(n.type) || Notification.EXPIRY_DAY.equals(n.type))
                    && today.isAfter(ms.expiryDate);
            if (superseded || stale) {
                n.status = Notification.CANCELLED;
                notifications.save(n);
                cancelled++;
                continue;
            }

            if (Notification.EXPIRED.equals(n.type) && Membership.ACTIVE.equals(ms.status)) {
                ms.status = Membership.EXPIRED;
                memberships.save(ms);
                expired++;
            }

            deliver(n, s);
            sent++;
        }

        // Safety net: anything past its expiry date is expired even if no notification was due.
        for (Membership ms : memberships.findByStatusAndExpiryDateBefore(Membership.ACTIVE, today)) {
            ms.status = Membership.EXPIRED;
            memberships.save(ms);
            expired++;
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("date", today.toString());
        result.put("sent", sent);
        result.put("cancelled", cancelled);
        result.put("membershipsMarkedExpired", expired);
        log.info("Notification run for {}: {}", today, result);
        return result;
    }

    private void deliver(Notification n, NotificationSettings s) {
        n.status = Notification.SENT;
        n.sentAt = clock.now();
        n.read = false;

        if (!s.whatsappEnabled || !whatsApp.isConfigured()) {
            n.whatsappStatus = s.whatsappEnabled ? "SKIPPED" : "NOT_SENT";
        } else {
            String phone = Notification.MANAGER.equals(n.recipientType)
                    ? s.managerPhone
                    : members.findById(n.memberId).map(m -> m.phone).orElse(null);
            if (Notification.MEMBER.equals(n.recipientType)
                    && members.findById(n.memberId).map(m -> !m.whatsappOptIn).orElse(true)) {
                n.whatsappStatus = "SKIPPED";
                notifications.save(n);
                return;
            }
            if (phone == null || phone.isBlank()) {
                n.whatsappStatus = "SKIPPED";
            } else {
                boolean sent = whatsApp.send(phone, n.title + "\n" + n.message);
                n.whatsappStatus = sent ? "SENT" : "FAILED";
                if (!sent && n.retryCount < 3) {
                    n.retryCount++;
                    n.nextRetryDate = clock.today().plusDays(1);
                    n.status = Notification.PENDING;
                    n.scheduledDate = n.nextRetryDate;
                }
            }
        }
        notifications.save(n);
    }

    // ---------- message text ----------

    private String title(String type, String recipient, Member member) {
        boolean toMember = Notification.MEMBER.equals(recipient);
        String who = toMember ? "Your" : member.name + "'s";
        return switch (type) {
            case Notification.T_MINUS_2 -> who + " membership is expiring soon";
            case Notification.EXPIRY_DAY -> who + " membership expires today";
            case Notification.EXPIRED -> who + " membership has expired";
            default -> "Renewal reminder: " + (toMember ? "your" : member.name + "'s") + " membership";
        };
    }

    private String message(String type, String recipient, Member member, Membership ms, NotificationSettings s) {
        boolean toMember = Notification.MEMBER.equals(recipient);
        String date = ms.expiryDate.format(DATE_FMT);
        String plan = ms.planName == null ? "gym" : ms.planName;
        String gym = s.gymName;
        if (toMember) {
            return switch (type) {
                case Notification.T_MINUS_2 -> "Hi " + member.name + ", your " + plan + " membership at " + gym
                        + " expires on " + date + " (in " + s.reminderDaysBefore + " days). Renew now to keep training without a break.";
                case Notification.EXPIRY_DAY -> "Hi " + member.name + ", your " + plan + " membership at " + gym
                        + " expires today (" + date + "). Renew today to continue.";
                case Notification.EXPIRED -> "Hi " + member.name + ", your " + plan + " membership at " + gym
                        + " expired on " + date + ". Please renew to keep your access.";
                default -> "Hi " + member.name + ", we miss you at " + gym + "! Your membership expired on "
                        + date + ". Renew whenever you are ready and we will get you back on track.";
            };
        }
        String who = member.name + (member.phone != null ? " (" + member.phone + ")" : "");
        return switch (type) {
            case Notification.T_MINUS_2 -> who + " - " + plan + " membership expires on " + date + " (in " + s.reminderDaysBefore + " days).";
            case Notification.EXPIRY_DAY -> who + " - " + plan + " membership expires today (" + date + ").";
            case Notification.EXPIRED -> who + " - " + plan + " membership expired on " + date + " and is now marked EXPIRED.";
            default -> who + " has not renewed since " + date + ". This is the final follow-up reminder.";
        };
    }
}
