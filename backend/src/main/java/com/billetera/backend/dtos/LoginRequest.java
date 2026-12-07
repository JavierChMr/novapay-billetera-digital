package com.billetera.backend.dtos;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank(message = "Ingresa tu correo electrónico o celular.")
        String identifier,

        @NotBlank(message = "Ingresa tu contraseña.")
        String password
) {
}
