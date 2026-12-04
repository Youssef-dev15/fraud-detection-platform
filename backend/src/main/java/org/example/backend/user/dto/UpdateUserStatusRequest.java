package org.example.backend.user.dto;

import jakarta.validation.constraints.NotNull;
import org.example.backend.user.enums.UserStatus;

public record UpdateUserStatusRequest(@NotNull UserStatus status) {}