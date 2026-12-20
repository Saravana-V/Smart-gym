package com.smartgym.controller;

import com.smartgym.model.Member;
import com.smartgym.model.Trainer;
import com.smartgym.repository.MemberRepository;
import com.smartgym.repository.TrainerRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/trainers")
public class TrainerController {
    private final TrainerRepository trainers;
    private final MemberRepository members;

    public TrainerController(TrainerRepository trainers, MemberRepository members) {
        this.trainers = trainers;
        this.members = members;
    }

    @GetMapping
    public List<Trainer> list() {
        return trainers.findAll();
    }

    @GetMapping("/{id}")
    public Trainer get(@PathVariable String id) {
        return find(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Trainer create(@RequestBody Trainer in) {
        if (in.name == null || in.name.isBlank()) throw bad("Trainer name is required");
        in.id = null;
        if (in.schedule == null) in.schedule = new ArrayList<>();
        return trainers.save(in);
    }

    @PutMapping("/{id}")
    public Trainer update(@PathVariable String id, @RequestBody Trainer in) {
        Trainer t = find(id);
        if (in.name == null || in.name.isBlank()) throw bad("Trainer name is required");
        t.name = in.name;
        t.phone = in.phone;
        t.email = in.email;
        t.specialization = in.specialization;
        t.bio = in.bio;
        t.schedule = in.schedule != null ? in.schedule : new ArrayList<>();
        t.active = in.active;
        return trainers.save(t);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        Trainer t = find(id);
        for (Member m : members.findByTrainerId(id)) {
            m.trainerId = null;
            members.save(m);
        }
        trainers.delete(t);
    }

    /** Members assigned to this trainer. */
    @GetMapping("/{id}/members")
    public List<Member> assigned(@PathVariable String id) {
        find(id);
        return members.findByTrainerId(id);
    }

    /** Assign a member to this trainer. Use trainer id "none" to unassign. */
    @PostMapping("/{id}/assign/{memberId}")
    public Member assign(@PathVariable String id, @PathVariable String memberId) {
        Member m = members.findById(memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Member not found"));
        if ("none".equals(id)) {
            m.trainerId = null;
        } else {
            Trainer t = find(id);
            if (!t.active) throw bad("This trainer is not active");
            m.trainerId = t.id;
        }
        return members.save(m);
    }

    private Trainer find(String id) {
        return trainers.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Trainer not found"));
    }

    private ResponseStatusException bad(String msg) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, msg);
    }
}
