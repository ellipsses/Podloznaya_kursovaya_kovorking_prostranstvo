package com.example.coworking.service;

import com.example.coworking.dto.UserDtos;
import com.example.coworking.model.Role;

public interface UserService {
    UserDtos.Response register(UserDtos.Registration request);
    UserDtos.Response create(String actor, UserDtos.Create request);
    UserDtos.Response profile(String email);
    UserDtos.Response updateProfile(String email, UserDtos.Profile request);
    UserDtos.ResponseList findAll(String query, Role role, Boolean blocked, boolean newestFirst);
    UserDtos.Response updateAccess(String actor, Long id, UserDtos.Access request);
    UserDtos.Response assignTariff(String actor, Long id, UserDtos.TariffAssignment request);
    void deleteById(String actor, Long id);
}
