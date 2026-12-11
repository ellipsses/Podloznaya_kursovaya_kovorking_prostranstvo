package com.example.coworking.service;

import com.example.coworking.dto.BookingDtos.Interval;
import com.example.coworking.dto.CatalogDtos.*;

import java.time.LocalDate;
import java.util.List;

public interface WorkspaceService {
    WorkspaceList findAll(Filter filter, int page, int size, String sort, boolean descending, boolean staff);
    WorkspaceDetails findById(Long id, boolean staff);
    WorkspaceSummary save(String actor, WorkspaceRequest request);
    WorkspaceSummary update(String actor, Long id, WorkspaceRequest request);
    void deleteById(String actor, Long id);
    List<Interval> availability(Long id, LocalDate date, boolean staff);
    Reference reference();
}
