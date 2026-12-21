package com.smartgym.controller;

import com.smartgym.dto.MemberView;
import com.smartgym.model.Member;
import com.smartgym.model.Membership;
import com.smartgym.service.MemberService;
import com.smartgym.service.MembershipService;
import com.smartgym.service.AuditService;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/members")
public class MemberController {
    private final MemberService service;
    private final MembershipService membershipService;
    private final AuditService audit;

    public MemberController(MemberService service, MembershipService membershipService, AuditService audit) {
        this.service = service;
        this.membershipService = membershipService;
        this.audit = audit;
    }

    @GetMapping
    public List<MemberView> list() {
        return service.listViews();
    }

    @GetMapping("/search")
    public Page<MemberView> search(@RequestParam(required = false, defaultValue = "") String q,
                                   Pageable pageable) {
        return service.search(q, pageable);
    }

    @GetMapping("/{id}")
    public MemberView get(@PathVariable String id) {
        return service.view(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Member create(@RequestBody Member member) {
        Member created = service.create(member);
        audit.record("CREATE", "MEMBER", created.id, "Created member " + created.name);
        return created;
    }

    @PutMapping("/{id}")
    public Member update(@PathVariable String id, @RequestBody Member member) {
        Member updated = service.update(id, member);
        audit.record("UPDATE", "MEMBER", id, "Updated member " + updated.name);
        return updated;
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
        audit.record("SOFT_DELETE", "MEMBER", id, "Soft-deleted member");
    }

    /** Membership history of one member (newest first). */
    @GetMapping("/{id}/memberships")
    public List<Membership> history(@PathVariable String id) {
        return membershipService.historyFor(id);
    }
}
