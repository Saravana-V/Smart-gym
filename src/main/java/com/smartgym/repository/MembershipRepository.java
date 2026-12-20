package com.smartgym.repository;

import com.smartgym.model.*;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface MembershipRepository extends MongoRepository<Membership, String> {
    List<Membership> findByMemberIdOrderByStartDateDesc(String memberId);
    List<Membership> findByMemberIdAndStatus(String memberId, String status);
    List<Membership> findByStatus(String status);
    List<Membership> findByStatusAndExpiryDateBetween(String status, LocalDate from, LocalDate to);
    List<Membership> findByStatusAndExpiryDateBefore(String status, LocalDate date);
}
