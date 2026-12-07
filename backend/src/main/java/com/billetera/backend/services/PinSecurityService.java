package com.billetera.backend.services;

import com.billetera.backend.dtos.ChangePinRequest;
import com.billetera.backend.dtos.SecuritySettingsResponse;
import com.billetera.backend.models.User;
import com.billetera.backend.repositories.UserRepository;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PinSecurityService {

    public static final int MAX_FAILED_ATTEMPTS = 3;
    public static final long LOCK_DURATION_MINUTES = 15;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public record PinFailureResult(
            boolean locked,
            int remainingAttempts,
            LocalDateTime lockedUntil
    ) {
    }

    public boolean isCurrentlyLocked(User user, LocalDateTime now) {
        return user.getPinLockedUntil() != null && user.getPinLockedUntil().isAfter(now);
    }

    public long getRemainingLockSeconds(User user, LocalDateTime now) {
        if (!isCurrentlyLocked(user, now)) {
            return 0L;
        }
        return Math.max(1L, Duration.between(now, user.getPinLockedUntil()).getSeconds());
    }

    public void ensurePinNotLocked(User user) {
        LocalDateTime now = LocalDateTime.now();
        if (isCurrentlyLocked(user, now)) {
            long seconds = getRemainingLockSeconds(user, now);
            throw new BusinessException(
                    HttpStatus.LOCKED,
                    "Tus transferencias están bloqueadas temporalmente por 3 intentos fallidos de PIN. Intenta nuevamente en "
                            + formatDuration(seconds) + "."
            );
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public PinFailureResult recordFailedPinAttempt(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Usuario no encontrado."));

        LocalDateTime now = LocalDateTime.now();
        if (user.getPinLockedUntil() != null && !user.getPinLockedUntil().isAfter(now)) {
            user.setFailedPinAttempts(0);
            user.setPinLockedUntil(null);
        }

        int attempts = user.getFailedPinAttempts() + 1;
        user.setFailedPinAttempts(attempts);

        if (attempts >= MAX_FAILED_ATTEMPTS) {
            LocalDateTime lockedUntil = now.plusMinutes(LOCK_DURATION_MINUTES);
            user.setPinLockedUntil(lockedUntil);
            userRepository.save(user);
            return new PinFailureResult(true, 0, lockedUntil);
        }

        userRepository.save(user);
        return new PinFailureResult(false, MAX_FAILED_ATTEMPTS - attempts, null);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void resetFailedPinAttempts(UUID userId) {
        userRepository.findById(userId).ifPresent(user -> {
            if (user.getFailedPinAttempts() > 0 || user.getPinLockedUntil() != null) {
                user.setFailedPinAttempts(0);
                user.setPinLockedUntil(null);
                userRepository.save(user);
            }
        });
    }

    @Transactional(readOnly = true)
    public SecuritySettingsResponse getSettings(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Usuario no encontrado."));
        return toSettingsResponse(user, null);
    }

    @Transactional
    public SecuritySettingsResponse setTransfersFrozen(UUID userId, boolean frozen) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Usuario no encontrado."));
        user.setTransfersFrozen(frozen);
        userRepository.save(user);

        String message = frozen
                ? "Envíos salientes congelados. Aún puedes recibir transferencias y recargar saldo."
                : "Envíos salientes habilitados nuevamente.";
        return toSettingsResponse(user, message);
    }

    @Transactional
    public SecuritySettingsResponse changePin(UUID userId, ChangePinRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Usuario no encontrado."));

        ensurePinNotLocked(user);

        if (!passwordEncoder.matches(request.currentPin(), user.getPinHash())) {
            PinFailureResult failure = recordFailedPinAttempt(userId);
            if (failure.locked()) {
                throw new BusinessException(
                        HttpStatus.LOCKED,
                        "PIN actual incorrecto. Alcanzaste 3 intentos fallidos; las operaciones con PIN quedaron bloqueadas por 15 minutos."
                );
            }
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "El PIN actual es incorrecto. Te quedan " + failure.remainingAttempts()
                            + (failure.remainingAttempts() == 1 ? " intento." : " intentos.")
            );
        }

        if (request.currentPin().equals(request.newPin())) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "El nuevo PIN debe ser diferente al PIN actual."
            );
        }

        user.setPinHash(passwordEncoder.encode(request.newPin()));
        user.setFailedPinAttempts(0);
        user.setPinLockedUntil(null);
        userRepository.save(user);

        return toSettingsResponse(user, "PIN transaccional actualizado correctamente.");
    }

    public SecuritySettingsResponse toSettingsResponse(User user, String message) {
        LocalDateTime now = LocalDateTime.now();
        boolean locked = isCurrentlyLocked(user, now);
        long remaining = getRemainingLockSeconds(user, now);
        int effectiveAttempts = (user.getPinLockedUntil() != null && !locked) ? 0 : user.getFailedPinAttempts();

        return new SecuritySettingsResponse(
                user.isTransfersFrozen(),
                effectiveAttempts,
                locked,
                locked ? user.getPinLockedUntil() : null,
                remaining,
                message
        );
    }

    public String formatDuration(long totalSeconds) {
        long minutes = totalSeconds / 60;
        long seconds = totalSeconds % 60;
        if (minutes > 0 && seconds > 0) {
            return minutes + " min " + seconds + " seg";
        }
        if (minutes > 0) {
            return minutes + (minutes == 1 ? " minuto" : " minutos");
        }
        return seconds + (seconds == 1 ? " segundo" : " segundos");
    }
}
