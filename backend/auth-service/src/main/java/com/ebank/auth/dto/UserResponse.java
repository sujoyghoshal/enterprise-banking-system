package com.ebank.auth.dto;

import java.time.Instant;
import java.util.UUID;

public record UserResponse(UUID id, String email, String fullName, String phone, String role, String status,
                           Instant createdAt) {
}
