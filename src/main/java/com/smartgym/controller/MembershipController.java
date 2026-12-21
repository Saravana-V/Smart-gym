package com.smartgym.controller;

import com.smartgym.model.Membership;
import com.smartgym.model.MembershipPlan;
import com.smartgym.repository.MembershipPlanRepository;
import com.smartgym.service.MembershipService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;

/** Plans (/api/plans) and buying / renewing / cancelling memberships (/api/memberships). */
@RestController
@RequestMapping("/api")
public class MembershipController {
    private final MembershipService service;
    private final MembershipPlanRepository plans;

    public MembershipController(MembershipService service, MembershipPlanRepository plans) {
        this.service = service;
        this.plans = plans;
    }

    // ----- plans -----

    @GetMapping("/plans")
    public List<MembershipPlan> listPlans() {
        return plans.findAll();
    }

    @PostMapping("/plans")
    @ResponseStatus(HttpStatus.CREATED)
    public MembershipPlan createPlan(@RequestBody MembershipPlan in) {
        validate(in);
        in.id = null;
        return plans.save(in);
    }

    @PutMapping("/plans/{id}")
    public MembershipPlan updatePlan(@PathVariable String id, @RequestBody MembershipPlan in) {
        MembershipPlan p = plans.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Plan not found"));
        validate(in);
        p.name = in.name;
        p.durationMonths = in.durationMonths;
        p.price = in.price;
        p.description = in.description;
        p.active = in.active;
        return plans.save(p);
    }

    /** Plans are never deleted (old memberships point to them); they are switched off instead. */
    @PostMapping("/plans/{id}/toggle")
    public MembershipPlan togglePlan(@PathVariable String id) {
        MembershipPlan p = plans.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Plan not found"));
        p.active = !p.active;
        return plans.save(p);
    }

    private void validate(MembershipPlan p) {
        if (p.name == null || p.name.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Plan name is required");
        if (p.durationMonths < 1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Duration must be at least 1 month");
        if (p.price == null || p.price.compareTo(BigDecimal.ZERO) < 0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Price cannot be negative");
    }

    // ----- memberships -----

    /** Buy a plan for a member, or renew. Also creates payments and schedules the expiry notifications. */
    @PostMapping("/memberships")
    @ResponseStatus(HttpStatus.CREATED)
    public Membership purchase(@RequestBody MembershipService.PurchaseRequest req) {
        return service.purchase(req);
    }

    @PostMapping("/memberships/{id}/cancel")
    public Membership cancel(@PathVariable String id) {
        return service.cancel(id);
    }
}
