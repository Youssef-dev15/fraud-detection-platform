package org.example.backend.DEMO;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.backend.account.model.Account;
import org.example.backend.account.repository.AccountRepository;
import org.example.backend.user.enums.Role;
import org.example.backend.user.enums.UserStatus;
import org.example.backend.user.model.User;
import org.example.backend.user.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@Profile("dev") // demo users with a known password must never exist outside development
@RequiredArgsConstructor
@Slf4j
public class DemoDataSeeder implements CommandLineRunner {

    private static final String DEMO_PASSWORD = "Demo@1234";

    private final UserRepository userRepository;
    private final AccountRepository accountRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.count() > 0) {
            return;
        }
        String hash = passwordEncoder.encode(DEMO_PASSWORD);

        createStaff("admin@demo.tn", "Demo Admin", Role.ADMIN, hash);
        createStaff("analyst@demo.tn", "Demo Analyst", Role.ANALYST, hash);

        createClient("client1@demo.tn", "Amel Ben Salah", "TN0000000001", "5000.000", hash);
        createClient("client2@demo.tn", "Yassine Trabelsi", "TN0000000002", "1200.500", hash);
        createClient("client3@demo.tn", "Sonia Gharbi", "TN0000000003", "250.000", hash);

        log.info("Demo data created");
    }

    private void createStaff(String email, String name, Role role, String hash) {
        userRepository.save(User.builder()
                .email(email).passwordHash(hash)
                .fullName(name).role(role).status(UserStatus.ACTIVE)
                .build());
    }

    private void createClient(String email, String name, String number,
                              String balance, String hash) {
        User user = userRepository.save(User.builder()
                .email(email).passwordHash(hash)
                .fullName(name).role(Role.CLIENT).status(UserStatus.ACTIVE)
                .build());
        accountRepository.save(Account.builder()
                .user(user).accountNumber(number)
                .balance(new BigDecimal(balance)) // string constructor, never a double
                .build());
    }
}