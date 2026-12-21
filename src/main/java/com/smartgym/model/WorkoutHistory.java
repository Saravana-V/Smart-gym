package com.smartgym.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Document(collection = "workout_history")
public class WorkoutHistory {
    @Id
    public String id;
    public String workoutPlanId;
    public String memberId;
    public LocalDate date;
    public LocalDateTime completedAt;
    public String exerciseName;
    public int setsCompleted;
    public int repsCompleted;
    public String notes;
}
