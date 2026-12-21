package com.smartgym.service;

import com.smartgym.config.GymClock;
import com.smartgym.dto.MemberView;
import com.smartgym.model.Member;
import com.smartgym.model.Membership;
import com.smartgym.repository.MemberRepository;
import com.smartgym.repository.MembershipRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class MemberService {
    private final MemberRepository members;
    private final MembershipRepository memberships;
    private final NotificationService notificationService;
    private final GymClock clock;

    public MemberService(MemberRepository members, MembershipRepository memberships,
                         NotificationService notificationService, GymClock clock) {
        this.members = members;
        this.memberships = memberships;
        this.notificationService = notificationService;
        this.clock = clock;
    }

    public Member find(String id) {
        Member member = members.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Member not found"));
        if (member.deleted) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Member not found");
        }
        return member;
    }

    public Member create(Member in) {
        validate(in, null);
        Member m = new Member();
        copy(in, m);
        m.joinDate = in.joinDate != null ? in.joinDate : clock.today();
        m.active = true;
        m.deleted = false;
        return members.save(m);
    }

    public Member update(String id, Member in) {
        Member m = find(id);
        validate(in, id);
        copy(in, m);
        if (in.joinDate != null) m.joinDate = in.joinDate;
        return members.save(m);
    }

    public Member setActive(String id, boolean active) {
        Member m = find(id);
        m.active = active;
        if (!active) notificationService.cancelPendingForMember(id, null);
        return members.save(m);
    }

    /** Soft delete: keeps memberships, payments and attendance while removing the member from active lists. */
    public void delete(String id) {
        Member m = find(id);
        notificationService.cancelPendingForMember(id, null);
        m.deleted = true;
        m.active = false;
        members.save(m);
    }

    /** All members with their current membership state (one membership query for everyone). */
    public List<MemberView> listViews() {
        Map<String, List<Membership>> byMember = new HashMap<>();
        for (Membership ms : memberships.findAll()) {
            byMember.computeIfAbsent(ms.memberId, k -> new ArrayList<>()).add(ms);
        }
        var today = clock.today();
        List<MemberView> out = new ArrayList<>();
        for (Member m : members.findAll()) {
            if (m.deleted) continue;
            out.add(MemberView.of(m, byMember.getOrDefault(m.id, List.of()), today));
        }
        out.sort((a, b) -> String.valueOf(a.member.name).compareToIgnoreCase(String.valueOf(b.member.name)));
        return out;
    }

    public MemberView view(String id) {
        Member m = find(id);
        return MemberView.of(m, memberships.findByMemberIdOrderByStartDateDesc(id), clock.today());
    }

    public Page<MemberView> search(String query, Pageable pageable) {
        String normalizedQuery = query == null ? "" : query.trim().toLowerCase();
        List<MemberView> matches = listViews().stream()
                .filter(view -> {
                    Member m = view.member;
                    if (m.deleted) return false;
                    if (normalizedQuery.isEmpty()) return true;
                    String phone = normalizePhone(m.phone);
                    String searchPhone = normalizePhone(normalizedQuery);
                    return containsIgnoreCase(m.name, normalizedQuery)
                            || containsIgnoreCase(m.phone, normalizedQuery)
                            || containsIgnoreCase(m.email, normalizedQuery)
                            || (!searchPhone.isEmpty() && phone.contains(searchPhone));
                })
                .sorted((a, b) -> String.valueOf(a.member.name).compareToIgnoreCase(String.valueOf(b.member.name)))
                .toList();
        int start = (int) pageable.getOffset();
        int end = Math.min(start + pageable.getPageSize(), matches.size());
        List<MemberView> page = start >= matches.size() ? List.of() : matches.subList(start, end);
        return new PageImpl<>(page, pageable, matches.size());
    }

    private void validate(Member in, String selfId) {
        if (in.name == null || in.name.isBlank()) throw bad("Name is required");
        if (in.phone == null || in.phone.isBlank()) throw bad("Phone number is required");
        String digits = normalizePhone(in.phone);
        if (digits.length() < 10 || digits.length() > 15) throw bad("Phone number must contain 10 to 15 digits");
        if (in.email != null && !in.email.isBlank()
                && !in.email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw bad("Email address is invalid");
        }
        for (Member existing : members.findAll()) {
            if (existing.deleted || existing.id.equals(selfId)) continue;
            if (normalizePhone(existing.phone).equals(digits)) {
                throw bad("A member with this phone number already exists");
            }
        }
    }

    private void copy(Member from, Member to) {
        to.name = from.name.trim();
        to.phone = from.phone.trim();
        to.email = from.email;
        to.gender = from.gender;
        to.dateOfBirth = from.dateOfBirth;
        to.address = from.address;
        to.emergencyContact = from.emergencyContact;
        to.trainerId = from.trainerId;
        to.notes = from.notes;
        to.whatsappOptIn = from.whatsappOptIn;
    }

    private ResponseStatusException bad(String msg) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, msg);
    }

    private static boolean containsIgnoreCase(String value, String query) {
        return value != null && value.toLowerCase().contains(query);
    }

    private static String normalizePhone(String phone) {
        if (phone == null) return "";
        String digits = phone.replaceAll("[^0-9]", "");
        if (digits.length() == 12 && digits.startsWith("91")) return digits.substring(2);
        return digits;
    }
}
