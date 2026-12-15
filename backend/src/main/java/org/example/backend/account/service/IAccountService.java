package org.example.backend.account.service;
import org.example.backend.account.dto.AccountResponse;
import org.example.backend.account.dto.AdminAccountResponse;
import org.example.backend.common.DTO.PageResponse;

import java.util.UUID;

public interface IAccountService {
    AccountResponse getByUserId(UUID userId);
    PageResponse<AdminAccountResponse> listAll(int page, int size);

}