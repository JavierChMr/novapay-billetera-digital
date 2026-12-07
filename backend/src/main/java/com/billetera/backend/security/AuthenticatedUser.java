package com.billetera.backend.security;

import java.util.UUID;

public record AuthenticatedUser(
        UUID userId,
        String email,
        String fullName
) {
}
