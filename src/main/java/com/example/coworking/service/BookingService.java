package com.example.coworking.service;

import com.example.coworking.dto.BookingDtos.*;
import com.example.coworking.model.BookingStatus;

import java.time.LocalDate;
import java.util.List;

public interface BookingService {
    Response create(String actor, Request request);
    Response createForClient(String actor, ForClient request);
    Response move(String actor, Long id, Update request);
    Response change(String actor, Long id, Action request, boolean manager);
    Response findById(String actor, Long id, boolean manager);
    List<Response> findAll(String actor, boolean manager, BookingStatus status, LocalDate from, LocalDate to,
                           Long workspaceId, Long clientId, String sort, boolean descending);
}
