package com.joao1paulo.springproductapi.dto.auth;

import com.joao1paulo.springproductapi.model.Role;
import com.joao1paulo.springproductapi.model.User;

public record UserResponse(
        Long id,
        String name,
        String email,
        Role role
) {
    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getName(), user.getEmail(), user.getRole());
    }
}