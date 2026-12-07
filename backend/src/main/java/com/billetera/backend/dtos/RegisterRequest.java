package com.billetera.backend.dtos;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "El nombre completo es obligatorio.")
        @Size(min = 3, max = 120, message = "El nombre completo debe tener entre 3 y 120 caracteres.")
        String fullName,

        @NotBlank(message = "El correo electrónico es obligatorio.")
        @Email(message = "Ingresa un correo electrónico válido.")
        @Size(max = 150, message = "El correo electrónico es demasiado largo.")
        String email,

        @NotBlank(message = "El celular es obligatorio.")
        @Pattern(regexp = "^\\d{9}$", message = "El celular debe tener exactamente 9 dígitos numéricos.")
        String phone,

        @NotBlank(message = "La contraseña es obligatoria.")
        @Size(min = 6, max = 72, message = "La contraseña debe tener al menos 6 caracteres.")
        String password,

        @NotBlank(message = "El PIN transaccional es obligatorio.")
        @Pattern(regexp = "^\\d{4}$", message = "El PIN transaccional debe tener exactamente 4 dígitos numéricos.")
        String pin
) {
}
