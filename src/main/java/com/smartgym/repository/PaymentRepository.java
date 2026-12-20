package com.smartgym.repository;

import com.smartgym.model.*;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends MongoRepository<Payment, String> {
    List<Payment> findByMemberIdOrderByCreatedDateDesc(String memberId);
    List<Payment> findByStatus(String status);
    List<Payment> findByStatusAndPaidDateBetween(String status, LocalDate from, LocalDate to);
    boolean existsByReceiptNo(String receiptNo);
}
