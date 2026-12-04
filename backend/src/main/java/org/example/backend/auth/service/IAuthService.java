package org.example.backend.auth.service;

import org.example.backend.auth.DTO.LoginRequest;
import org.example.backend.auth.DTO.LoginResponse;

public interface IAuthService {
    LoginResponse login(LoginRequest request);
}
