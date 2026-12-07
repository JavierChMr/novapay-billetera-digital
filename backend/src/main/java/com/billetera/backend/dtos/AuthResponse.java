package com.billetera.backend.dtos;

import java.math.BigDecimal;
import java.util.UUID;

public record AuthResponse(
        String token,
        UUID userId,
        String fullName,
        String email,
        String phone,
        String accountNumber,
        BigDecimal balance,
        String currency
) {
}
