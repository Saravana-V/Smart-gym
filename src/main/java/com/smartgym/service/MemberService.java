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
        return members.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Member not found"));
    }

    public Member create(Member in) {
        validate(in, null);
        Member m = new Member();
        copy(in, m);
        m.joinDate = in.joinDate != null ? in.joinDate : clock.today();
        m.active = true;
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

    /** Hard delete: removes the member and their memberships. Payments and attendance stay for the records. */
    public void delete(String id) {
        Member m = find(id);
        notificationService.cancelPendingForMember(id, null);
        memberships.deleteAll(memberships.findByMemberIdOrderByStartDateDesc(id));
        members.delete(m);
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
            out.add(MemberView.of(m, byMember.getOrDefault(m.id, List.of()), today));
        }
        out.sort((a, b) -> String.valueOf(a.member.name).compareToIgnoreCase(String.valueOf(b.member.name)));
        return out;
    }

    public MemberView view(String id) {
        Member m = find(id);
        return MemberView.of(m, memberships.findByMemberIdOrderByStartDateDesc(id), clock.today());
    }

    private void validate(Member in, String selfId) {
        if (in.name == null || in.name.isBlank()) throw bad("Name is required");
        if (in.phone == null || in.phone.isBlank()) throw bad("Phone number is required");
        String digits = in.phone.replaceAll("[^0-9]", "");
        if (digits.length() < 10) throw bad("Phone number must have at least 10 digits");
        members.findByPhone(in.phone.trim()).ifPresent(existing -> {
            if (!existing.id.equals(selfId)) throw bad("A member with this phone number already exists");
        });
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
    }

    private ResponseStatusException bad(String msg) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, msg);
    }
}
