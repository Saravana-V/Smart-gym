package com.smartgym.dto;

import com.smartgym.model.Member;
import com.smartgym.model.Membership;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/** A member plus the state of their membership (ACTIVE, EXPIRED, UPCOMING or NONE). */
public class MemberView {
    public Member member;
    public String status;
    public String planName;
    public String membershipId;
    public LocalDate startDate;
    public LocalDate expiryDate;
    public Long daysLeft;

    /**
     * Works out the membership state from the member's memberships.
     * ACTIVE and RENEWED memberships both give access; RENEWED just means a newer one follows it.
     */
    public static MemberView of(Member member, List<Membership> memberships, LocalDate today) {
        MemberView v = new MemberView();
        v.member = member;

        Membership coverageEnd = null;   // valid membership with the latest expiry
        boolean coveringToday = false;
        Membership upcoming = null;
        Membership lastEver = null;      // latest of any non-cancelled membership

        for (Membership ms : memberships) {
            if (Membership.CANCELLED.equals(ms.status)) continue;
            if (lastEver == null || ms.expiryDate.isAfter(lastEver.expiryDate)) lastEver = ms;

            boolean grantsAccess = Membership.ACTIVE.equals(ms.status) || Membership.RENEWED.equals(ms.status);
            if (!grantsAccess) continue;
            if (coverageEnd == null || ms.expiryDate.isAfter(coverageEnd.expiryDate)) coverageEnd = ms;
            if (!ms.startDate.isAfter(today) && !ms.expiryDate.isBefore(today)) coveringToday = true;
            if (ms.startDate.isAfter(today) && (upcoming == null || ms.startDate.isBefore(upcoming.startDate))) upcoming = ms;
        }

        Membership shown;
        if (coveringToday) {
            v.status = "ACTIVE";
            shown = coverageEnd;
        } else if (upcoming != null) {
            v.status = "UPCOMING";
            shown = upcoming;
        } else if (lastEver != null) {
            v.status = "EXPIRED";
            shown = lastEver;
        } else {
            v.status = "NONE";
            shown = null;
        }

        if (shown != null) {
            v.planName = shown.planName;
            v.membershipId = shown.id;
            v.startDate = shown.startDate;
            v.expiryDate = shown.expiryDate;
            v.daysLeft = ChronoUnit.DAYS.between(today, shown.expiryDate);
        }
        return v;
    }
}
