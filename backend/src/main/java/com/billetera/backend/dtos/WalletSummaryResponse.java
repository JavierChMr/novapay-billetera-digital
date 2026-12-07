package com.billetera.backend.dtos;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record WalletSummaryResponse(
        UUID walletId,
        String accountNumber,
        BigDecimal balance,
        String currency,
        String fullName,
        String email,
        String phone,
        boolean transfersFrozen,
        int failedPinAttempts,
        boolean pinLocked,
        LocalDateTime pinLockedUntil,
        long remainingLockSeconds
) {
}
