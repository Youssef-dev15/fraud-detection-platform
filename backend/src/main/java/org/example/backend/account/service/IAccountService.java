package org.example.backend.account.service;
import org.example.backend.account.dto.AccountResponse;

import java.util.UUID;

public interface IAccountService {
    AccountResponse getByUserId(UUID userId);
}