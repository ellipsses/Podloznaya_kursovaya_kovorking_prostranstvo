package com.example.coworking.mapper;

import com.example.coworking.dto.UserDtos;
import com.example.coworking.model.User;

public interface UserMapper {
    User toEntity(UserDtos.Registration request);
    UserDtos.Response toResponse(User user);
}
