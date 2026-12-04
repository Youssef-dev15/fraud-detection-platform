package org.example.backend.user.service;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.example.backend.common.DTO.PageResponse;
import org.example.backend.common.exception.BusinessRuleException;
import org.example.backend.common.exception.ResourceNotFoundException;
import org.example.backend.user.dto.UserResponse;
import org.example.backend.user.enums.UserStatus;
import org.example.backend.user.model.User;
import org.example.backend.user.repository.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserService implements IUserService {

    private final UserRepository userRepository;

    @Override
    public UserResponse getById(UUID id) {
        return UserResponse.from(findOrThrow(id));
    }

    @Override
    public PageResponse<UserResponse> list(int page, int size) {
        // Sort is fixed on the server: clients must not choose the sorted column
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.from(userRepository.findAll(pageable).map(UserResponse::from));
    }

    @Override
    @Transactional
    public UserResponse changeStatus(UUID adminId, UUID targetId, UserStatus newStatus) {
        if (newStatus != UserStatus.ACTIVE && newStatus != UserStatus.SUSPENDED) {
            throw new BusinessRuleException("Status can only be set to ACTIVE or SUSPENDED");
        }
        if (adminId.equals(targetId)) {
            throw new BusinessRuleException("You cannot change your own status");
        }
        User user = findOrThrow(targetId);
        if (user.getStatus() == UserStatus.PENDING_VERIFICATION) {
            throw new BusinessRuleException("User has not verified their email yet");
        }
        user.setStatus(newStatus);
        return UserResponse.from(userRepository.save(user));
    }

    private User findOrThrow(UUID id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}