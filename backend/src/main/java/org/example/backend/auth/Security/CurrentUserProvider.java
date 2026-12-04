package org.example.backend.auth.Security;

import java.util.UUID;

public interface CurrentUserProvider {
    UUID getCurrentUserId();
}