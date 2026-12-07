package com.billetera.backend.dtos;

import java.time.LocalDateTime;

public record SecuritySettingsResponse(
        boolean transfersFrozen,
        int failedPinAttempts,
        boolean pinLocked,
        LocalDateTime pinLockedUntil,
        long remainingLockSeconds,
        String message
) {
}
