package com.smartgym.service;

import com.smartgym.config.GymClock;
import com.smartgym.model.Member;
import com.smartgym.model.Membership;
import com.smartgym.model.MembershipPlan;
import com.smartgym.repository.MemberRepository;
import com.smartgym.repository.MembershipPlanRepository;
import com.smartgym.repository.MembershipRepository;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MembershipServiceTest {
    @Test
    void rejectsOverlappingMembershipPeriod() {
        MembershipRepository memberships = mock(MembershipRepository.class);
        MembershipPlanRepository plans = mock(MembershipPlanRepository.class);
        MemberRepository members = mock(MemberRepository.class);
        GymClock clock = mock(GymClock.class);

        Member member = new Member();
        member.id = "m1";
        member.active = true;
        MembershipPlan plan = new MembershipPlan();
        plan.id = "p1";
        plan.active = true;
        plan.durationMonths = 1;
        plan.price = BigDecimal.valueOf(1000);

        Membership existing = new Membership();
        existing.id = "old";
        existing.status = Membership.ACTIVE;
        existing.startDate = LocalDate.of(2026, 1, 1);
        existing.expiryDate = LocalDate.of(2026, 1, 31);

        when(clock.today()).thenReturn(LocalDate.of(2026, 1, 15));
        when(members.findById("m1")).thenReturn(Optional.of(member));
        when(plans.findById("p1")).thenReturn(Optional.of(plan));
        when(memberships.findByMemberIdAndStatus("m1", Membership.ACTIVE)).thenReturn(List.of(existing));
        when(memberships.findByMemberIdOrderByStartDateDesc("m1")).thenReturn(List.of(existing));

        MembershipService service = new MembershipService(memberships, plans, members,
                mock(PaymentService.class), mock(NotificationService.class), clock);
        MembershipService.PurchaseRequest request = new MembershipService.PurchaseRequest();
        request.memberId = "m1";
        request.planId = "p1";
        request.startDate = LocalDate.of(2026, 1, 20);

        assertThrows(ResponseStatusException.class, () -> service.purchase(request));
        verify(memberships, never()).save(any());
    }
}
