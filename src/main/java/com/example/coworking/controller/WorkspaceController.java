package com.example.coworking.controller;

import com.example.coworking.dto.BookingDtos.Interval;
import com.example.coworking.dto.CatalogDtos.*;
import com.example.coworking.service.WorkspaceService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Каталог")
public class WorkspaceController {
    private final WorkspaceService workspaces;

    @GetMapping("/workspaces")
    public WorkspaceList findAll(@Valid @ModelAttribute Filter filter,
                                 @RequestParam(defaultValue = "0") int page,
                                 @RequestParam(defaultValue = "10") int size,
                                 @RequestParam(defaultValue = "name") String sort,
                                 @RequestParam(defaultValue = "false") boolean descending,
                                 jakarta.servlet.http.HttpServletRequest request) {
        return workspaces.findAll(filter, page, size, sort, descending, request.isUserInRole("MANAGER"));
    }

    @GetMapping({"/workspaces/{id}", "/workspaces/info/{id}"})
    public WorkspaceDetails details(@PathVariable Long id, jakarta.servlet.http.HttpServletRequest request) {
        return workspaces.findById(id, request.isUserInRole("MANAGER"));
    }

    @PostMapping("/workspaces/save")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('MANAGER')")
    public WorkspaceSummary save(Principal actor, @RequestBody @Valid WorkspaceRequest request) {
        return workspaces.save(actor.getName(), request);
    }

    @PutMapping("/workspaces/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    public WorkspaceSummary update(Principal actor, @PathVariable Long id, @RequestBody @Valid WorkspaceRequest request) {
        return workspaces.update(actor.getName(), id, request);
    }

    @DeleteMapping("/workspaces/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('MANAGER')")
    public void delete(Principal actor, @PathVariable Long id) {
        workspaces.deleteById(actor.getName(), id);
    }

    @GetMapping("/workspaces/{id}/availability")
    public List<Interval> availability(@PathVariable Long id, @RequestParam LocalDate date,
                                       jakarta.servlet.http.HttpServletRequest request) {
        return workspaces.availability(id, date, request.isUserInRole("MANAGER"));
    }

    @GetMapping("/catalog")
    public Reference catalog() {
        return workspaces.reference();
    }
}
