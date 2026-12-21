package com.smartgym.repository;

import com.smartgym.model.*;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface MembershipPlanRepository extends MongoRepository<MembershipPlan, String> {
    List<MembershipPlan> findByActive(boolean active);
}
