package com.smartgym.service;

import com.smartgym.config.GymClock;
import com.smartgym.model.Member;
import com.smartgym.repository.MemberRepository;
import com.smartgym.repository.MembershipRepository;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MemberServiceTest {
    @Test
    void rejectsNormalizedDuplicatePhone() {
        MemberRepository members = mock(MemberRepository.class);
        Member existing = new Member();
        existing.id = "1";
        existing.phone = "+91 98765 43210";
        when(members.findAll()).thenReturn(List.of(existing));

        MemberService service = new MemberService(members, mock(MembershipRepository.class),
                mock(NotificationService.class), mock(GymClock.class));
        Member input = new Member();
        input.name = "New member";
        input.phone = "9876543210";

        assertThrows(ResponseStatusException.class, () -> service.create(input));
        verify(members, never()).save(any());
    }

    @Test
    void rejectsInvalidEmail() {
        MemberRepository members = mock(MemberRepository.class);
        when(members.findAll()).thenReturn(List.of());
        MemberService service = new MemberService(members, mock(MembershipRepository.class),
                mock(NotificationService.class), mock(GymClock.class));
        Member input = new Member();
        input.name = "New member";
        input.phone = "9876543210";
        input.email = "not-an-email";

        assertThrows(ResponseStatusException.class, () -> service.create(input));
    }

    @Test
    void softDeleteKeepsMemberRecordAndMembershipHistory() {
        MemberRepository members = mock(MemberRepository.class);
        MembershipRepository memberships = mock(MembershipRepository.class);
        NotificationService notifications = mock(NotificationService.class);
        Member member = new Member();
        member.id = "1";
        member.active = true;
        when(members.findById("1")).thenReturn(Optional.of(member));

        MemberService service = new MemberService(members, memberships, notifications, mock(GymClock.class));
        service.delete("1");

        verify(memberships, never()).deleteAll(any());
        verify(members).save(argThat(saved -> saved.deleted && !saved.active));
        verify(notifications).cancelPendingForMember("1", null);
    }
}
