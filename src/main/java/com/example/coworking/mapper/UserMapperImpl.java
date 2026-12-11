package com.example.coworking.mapper;

import com.example.coworking.dto.UserDtos;
import com.example.coworking.model.User;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
public class UserMapperImpl implements UserMapper {
    @Override
    public User toEntity(UserDtos.Registration request) {
        User user = new User();
        user.setFullName(request.fullName().strip());
        user.setPhone(request.phone());
        return user;
    }

    @Override
    public UserDtos.Response toResponse(User user) {
        return new UserDtos.Response(user.getId(), user.getEmail(), user.getFullName(), user.getPhone(),
                Set.copyOf(user.getRoles()), user.isBlocked(), user.getCreatedAt(),
                user.getTariff() == null ? null : user.getTariff().getId(), user.getTariffUntil());
    }
}
