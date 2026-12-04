package org.example.backend.user.service;

import org.example.backend.common.DTO.PageResponse;
import org.example.backend.user.dto.UserResponse;
import org.example.backend.user.enums.UserStatus;

import java.util.UUID;

public interface IUserService {
    UserResponse getById(UUID id);
    PageResponse<UserResponse> list(int page, int size);
    UserResponse changeStatus(UUID adminId, UUID targetId, UserStatus newStatus);
}