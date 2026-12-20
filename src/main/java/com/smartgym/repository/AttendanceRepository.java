package com.smartgym.repository;

import com.smartgym.model.*;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AttendanceRepository extends MongoRepository<Attendance, String> {
    List<Attendance> findByDate(LocalDate date);
    List<Attendance> findByMemberIdOrderByCheckInDesc(String memberId);
    List<Attendance> findByMemberIdAndDate(String memberId, LocalDate date);
    List<Attendance> findByDateBetween(LocalDate from, LocalDate to);
}
