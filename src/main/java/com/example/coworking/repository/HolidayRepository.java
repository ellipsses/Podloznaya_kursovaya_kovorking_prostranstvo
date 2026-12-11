package com.example.coworking.repository;

import com.example.coworking.model.Holiday;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HolidayRepository extends JpaRepository<Holiday, Long> {
    boolean existsByHolidayDate(java.time.LocalDate date);
}
