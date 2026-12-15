package org.example.backend.transaction.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.backend.auth.Security.CurrentUserProvider;
import org.example.backend.common.DTO.PageResponse;
import org.example.backend.transaction.dto.CreateTransactionRequest;
import org.example.backend.transaction.dto.TransactionResponse;
import org.example.backend.transaction.service.ItransactionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/transactions")
@RequiredArgsConstructor
public class TransactionController {

    private final ItransactionService transactionService;
    private final CurrentUserProvider currentUser;

    @PostMapping
    public ResponseEntity<TransactionResponse> create(
            @Valid @RequestBody CreateTransactionRequest request) {
        TransactionResponse response =
                transactionService.create(currentUser.getCurrentUserId(), request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(response.id()).toUri();
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping
    public PageResponse<TransactionResponse> history(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return transactionService.history(currentUser.getCurrentUserId(), page, size);
    }

    @GetMapping("/{id}")
    public TransactionResponse get(@PathVariable UUID id) {
        return transactionService.getById(currentUser.getCurrentUserId(), id);
    }
}