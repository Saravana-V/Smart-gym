package com.smartgym.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Collection: workout_plans. A plan with exercises, assigned to a member. */
@Document(collection = "workout_plans")
public class WorkoutPlan {
    public static class Exercise {
        public String name;
        public int sets;
        public int reps;
        public String notes;
        /** Day of the week or label, e.g. "Monday" or "Day 1". */
        public String day;
    }

    @Id
    public String id;
    public String name;
    public String goal;
    public String memberId;
    public String memberName;
    public String trainerId;
    public List<Exercise> exercises = new ArrayList<>();
    /** Days the member should train, e.g. ["Mon","Wed","Fri"]. */
    public List<String> scheduleDays = new ArrayList<>();
    public LocalDate startDate;
    public LocalDate endDate;
    public LocalDate createdDate;
}
