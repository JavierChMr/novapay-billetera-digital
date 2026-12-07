package com.billetera.backend.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ChangePinRequest(
        @NotBlank(message = "Ingresa tu PIN actual.")
        @Pattern(regexp = "^\\d{4}$", message = "El PIN actual debe tener exactamente 4 dígitos.")
        String currentPin,

        @NotBlank(message = "Ingresa tu nuevo PIN.")
        @Pattern(regexp = "^\\d{4}$", message = "El nuevo PIN debe tener exactamente 4 dígitos.")
        String newPin
) {
}
