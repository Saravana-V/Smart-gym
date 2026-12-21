package com.smartgym.repository;

import com.smartgym.model.WorkoutHistory;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface WorkoutHistoryRepository extends MongoRepository<WorkoutHistory, String> {
    List<WorkoutHistory> findByMemberIdOrderByCompletedAtDesc(String memberId);
    List<WorkoutHistory> findByWorkoutPlanIdOrderByCompletedAtDesc(String workoutPlanId);
}
