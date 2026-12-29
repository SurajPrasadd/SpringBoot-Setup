package com.sitarabeads.backend.dto;

import com.sitarabeads.backend.entity.Role;
import com.sitarabeads.backend.entity.User;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.Set;
import java.util.stream.Collectors;

@Data
@Builder
public class UserResponse {

    private Integer id;
    private String name;
    private String email;
    private Set<String> roles;
    private Instant createdAt;
    private Instant updatedAt;

    public static UserResponse from(User user) {
        Set<String> roleNames = user.getRoles() == null
                ? Set.of()
                : user.getRoles().stream()
                        .map(Role::getName)
                        .collect(Collectors.toSet());

        return UserResponse.builder()
                .id(user.getId())
                .name(user.getName())
                .email(user.getEmail())
                .roles(roleNames)
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .build();
    }
}
