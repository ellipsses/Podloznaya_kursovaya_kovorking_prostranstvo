package com.example.coworking.controller;

import com.example.coworking.service.StatisticsService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/stats")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Статистика")
public class StatisticsController {
    private final StatisticsService service;

    @GetMapping
    public StatisticsService.Report report(@RequestParam(required = false) LocalDate from,
                                           @RequestParam(required = false) LocalDate to, HttpServletRequest request) {
        return service.report(from, to, request.isUserInRole("ADMIN"));
    }
}
