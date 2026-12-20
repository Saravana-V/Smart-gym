package com.smartgym.controller;

import com.smartgym.dto.MemberView;
import com.smartgym.model.Member;
import com.smartgym.model.Membership;
import com.smartgym.service.MemberService;
import com.smartgym.service.MembershipService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/members")
public class MemberController {
    private final MemberService service;
    private final MembershipService membershipService;

    public MemberController(MemberService service, MembershipService membershipService) {
        this.service = service;
        this.membershipService = membershipService;
    }

    @GetMapping
    public List<MemberView> list() {
        return service.listViews();
    }

    @GetMapping("/{id}")
    public MemberView get(@PathVariable String id) {
        return service.view(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Member create(@RequestBody Member member) {
        return service.create(member);
    }

    @PutMapping("/{id}")
    public Member update(@PathVariable String id, @RequestBody Member member) {
        return service.update(id, member);
    }

    @PostMapping("/{id}/deactivate")
    public Member deactivate(@PathVariable String id) {
        return service.setActive(id, false);
    }

    @PostMapping("/{id}/activate")
    public Member activate(@PathVariable String id) {
        return service.setActive(id, true);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        service.delete(id);
    }

    /** Membership history of one member (newest first). */
    @GetMapping("/{id}/memberships")
    public List<Membership> history(@PathVariable String id) {
        return membershipService.historyFor(id);
    }
}
