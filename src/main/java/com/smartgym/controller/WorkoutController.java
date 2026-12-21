package com.smartgym.controller;

import com.smartgym.config.GymClock;
import com.smartgym.model.Member;
import com.smartgym.model.WorkoutPlan;
import com.smartgym.model.WorkoutHistory;
import com.smartgym.repository.MemberRepository;
import com.smartgym.repository.WorkoutPlanRepository;
import com.smartgym.repository.WorkoutHistoryRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/workouts")
public class WorkoutController {
    private final WorkoutPlanRepository workouts;
    private final MemberRepository members;
    private final GymClock clock;
    private final WorkoutHistoryRepository history;

    public WorkoutController(WorkoutPlanRepository workouts, MemberRepository members, GymClock clock,
                             WorkoutHistoryRepository history) {
        this.workouts = workouts;
        this.members = members;
        this.clock = clock;
        this.history = history;
    }

    /** Optional filter: ?memberId=... */
    @GetMapping
    public List<WorkoutPlan> list(@RequestParam(required = false) String memberId) {
        if (memberId != null && !memberId.isBlank()) return workouts.findByMemberId(memberId);
        return workouts.findAll();
    }

    @GetMapping("/{id}")
    public WorkoutPlan get(@PathVariable String id) {
        return find(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WorkoutPlan create(@RequestBody WorkoutPlan in) {
        WorkoutPlan w = new WorkoutPlan();
        apply(in, w);
        w.createdDate = clock.today();
        return workouts.save(w);
    }

    @PutMapping("/{id}")
    public WorkoutPlan update(@PathVariable String id, @RequestBody WorkoutPlan in) {
        WorkoutPlan w = find(id);
        apply(in, w);
        return workouts.save(w);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        workouts.delete(find(id));
    }

    @PostMapping("/{id}/history")
    @ResponseStatus(HttpStatus.CREATED)
    public WorkoutHistory logHistory(@PathVariable String id, @RequestBody WorkoutHistory in) {
        WorkoutPlan plan = find(id);
        in.workoutPlanId = id;
        in.memberId = plan.memberId;
        in.date = in.date != null ? in.date : clock.today();
        in.completedAt = java.time.LocalDateTime.now();
        return history.save(in);
    }

    @GetMapping("/{id}/history")
    public List<WorkoutHistory> history(@PathVariable String id) {
        find(id);
        return history.findByWorkoutPlanIdOrderByCompletedAtDesc(id);
    }

    private void apply(WorkoutPlan in, WorkoutPlan w) {
        if (in.name == null || in.name.isBlank()) throw bad("Workout plan name is required");
        if (in.memberId == null || in.memberId.isBlank()) throw bad("Choose the member this plan is for");
        Member m = members.findById(in.memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Member not found"));
        w.name = in.name;
        w.goal = in.goal;
        w.memberId = m.id;
        w.memberName = m.name;
        w.trainerId = in.trainerId != null && !in.trainerId.isBlank() ? in.trainerId : m.trainerId;
        w.exercises = in.exercises != null ? in.exercises : new ArrayList<>();
        w.scheduleDays = in.scheduleDays != null ? in.scheduleDays : new ArrayList<>();
        w.startDate = in.startDate;
        w.endDate = in.endDate;
    }

    private WorkoutPlan find(String id) {
        return workouts.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Workout plan not found"));
    }

    private ResponseStatusException bad(String msg) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, msg);
    }
}
