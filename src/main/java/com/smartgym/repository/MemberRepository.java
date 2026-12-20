package com.smartgym.repository;

import com.smartgym.model.*;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface MemberRepository extends MongoRepository<Member, String> {
    Optional<Member> findByPhone(String phone);
    List<Member> findByActive(boolean active);
    List<Member> findByTrainerId(String trainerId);
}
