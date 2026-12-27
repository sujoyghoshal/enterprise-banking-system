package com.ebank.auth.service;

import com.ebank.auth.dto.LoginRequest;
import com.ebank.auth.dto.RegisterRequest;
import com.ebank.auth.dto.TokenResponse;
import com.ebank.auth.dto.UserResponse;
import java.util.UUID;

public interface AuthService {

    UserResponse register(RegisterRequest request);

    TokenResponse login(LoginRequest request);

    TokenResponse refresh(String refreshToken);

    void logout(UUID userId, String refreshToken);

    UserResponse currentUser(UUID userId);
}
