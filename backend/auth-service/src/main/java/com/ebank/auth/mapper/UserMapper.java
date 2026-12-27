package com.ebank.auth.mapper;

import com.ebank.auth.domain.User;
import com.ebank.auth.dto.UserResponse;
import org.springframework.stereotype.Component;

@Component
public class UserMapper {

    public UserResponse toResponse(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getFullName(), user.getPhone(),
                user.getRole().name(), user.getStatus().name(), user.getCreatedAt());
    }
}
