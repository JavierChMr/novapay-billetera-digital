package com.billetera.backend.services;

import com.billetera.backend.dtos.AuthResponse;
import com.billetera.backend.dtos.LoginRequest;
import com.billetera.backend.dtos.RegisterRequest;
import com.billetera.backend.models.User;
import com.billetera.backend.models.Wallet;
import com.billetera.backend.repositories.UserRepository;
import com.billetera.backend.repositories.WalletRepository;
import com.billetera.backend.security.JwtService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String DEFAULT_CURRENCY = "PEN";

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String fullName = request.fullName().trim();
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        String phone = request.phone().trim();

        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Ya existe una cuenta registrada con este correo electrónico.");
        }

        if (userRepository.existsByPhone(phone)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Ya existe una cuenta registrada con este número de celular.");
        }

        User user = User.builder()
                .fullName(fullName)
                .email(email)
                .phone(phone)
                .passwordHash(passwordEncoder.encode(request.password()))
                .pinHash(passwordEncoder.encode(request.pin()))
                .build();

        User savedUser = userRepository.save(user);

        Wallet wallet = Wallet.builder()
                .accountNumber(generateUniqueAccountNumber())
                .balance(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                .currency(DEFAULT_CURRENCY)
                .user(savedUser)
                .build();

        Wallet savedWallet = walletRepository.save(wallet);
        String token = jwtService.generateToken(savedUser.getId(), savedUser.getEmail(), savedUser.getFullName());

        return new AuthResponse(
                token,
                savedUser.getId(),
                savedUser.getFullName(),
                savedUser.getEmail(),
                savedUser.getPhone(),
                savedWallet.getAccountNumber(),
                savedWallet.getBalance(),
                savedWallet.getCurrency()
        );
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String identifier = request.identifier().trim();

        User user = (identifier.contains("@")
                ? userRepository.findByEmailIgnoreCase(identifier)
                : userRepository.findByPhone(identifier))
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.UNAUTHORIZED,
                        "Credenciales incorrectas. Verifica tu correo o celular y contraseña."
                ));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BusinessException(
                    HttpStatus.UNAUTHORIZED,
                    "Credenciales incorrectas. Verifica tu correo o celular y contraseña."
            );
        }

        Wallet wallet = walletRepository.findByUserIdWithUser(user.getId())
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        "No se encontró la billetera asociada a esta cuenta."
                ));

        String token = jwtService.generateToken(user.getId(), user.getEmail(), user.getFullName());

        return new AuthResponse(
                token,
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                wallet.getAccountNumber(),
                wallet.getBalance(),
                wallet.getCurrency()
        );
    }

    private String generateUniqueAccountNumber() {
        for (int attempt = 0; attempt < 20; attempt++) {
            StringBuilder sb = new StringBuilder("19");
            for (int i = 0; i < 8; i++) {
                sb.append(SECURE_RANDOM.nextInt(10));
            }
            String candidate = sb.toString();
            if (!walletRepository.existsByAccountNumber(candidate)) {
                return candidate;
            }
        }
        throw new BusinessException(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "No se pudo generar un número de cuenta único. Intenta nuevamente."
        );
    }
}
