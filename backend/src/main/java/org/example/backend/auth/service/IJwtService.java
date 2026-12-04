package org.example.backend.auth.service;

import org.example.backend.user.model.User;

public interface IJwtService {
    String generateToken(User user);
}
