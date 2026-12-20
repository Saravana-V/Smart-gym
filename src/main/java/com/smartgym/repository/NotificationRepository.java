package com.smartgym.repository;

import com.smartgym.model.*;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends MongoRepository<Notification, String> {
    List<Notification> findByStatusAndScheduledDateLessThanEqual(String status, LocalDate date);
    List<Notification> findByMembershipIdAndStatus(String membershipId, String status);
    List<Notification> findByStatusOrderBySentAtDesc(String status);
    List<Notification> findByStatusAndRecipientTypeOrderBySentAtDesc(String status, String recipientType);
    List<Notification> findByStatusAndMemberIdOrderBySentAtDesc(String status, String memberId);
    List<Notification> findByStatusOrderByScheduledDateAsc(String status);
    List<Notification> findByMemberIdAndStatus(String memberId, String status);
    long countByStatusAndReadFalse(String status);
    boolean existsByMembershipIdAndTypeAndRecipientType(String membershipId, String type, String recipientType);
}
