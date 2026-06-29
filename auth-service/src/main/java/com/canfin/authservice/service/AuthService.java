package com.canfin.authservice.service;

import com.canfin.authservice.dto.AuthResponse;
import com.canfin.authservice.dto.LoginRequest;
import com.canfin.authservice.dto.RegisterRequest;

public interface AuthService {
    String register(RegisterRequest request);
    AuthResponse login(LoginRequest request);
    AuthResponse refreshToken(String refreshToken);
}
