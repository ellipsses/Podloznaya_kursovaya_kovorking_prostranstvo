package com.example.coworking.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.Set;
import java.util.HashSet;

@Entity
@Getter
@Setter
@Table(name = "workspaces")
public class Workspace {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "zone_id")
    private Zone zone;
    private String code;
    private String name;
    @Enumerated(EnumType.STRING)
    private WorkspaceType type;
    private int capacity;
    private BigDecimal pricePerHour;
    private String description;
    private boolean active;
    @ManyToMany
    @JoinTable(name = "workspace_amenities", joinColumns = @JoinColumn(name = "workspace_id"), inverseJoinColumns = @JoinColumn(name = "amenity_id"))
    private Set<Amenity> amenities = new HashSet<>();
}
