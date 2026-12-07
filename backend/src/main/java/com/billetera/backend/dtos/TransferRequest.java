package com.billetera.backend.dtos;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public record TransferRequest(
        @NotBlank(message = "Ingresa el celular o número de cuenta del destinatario.")
        String recipientIdentifier,

        @NotNull(message = "El monto es obligatorio.")
        @DecimalMin(value = "0.10", message = "El monto mínimo de transferencia es S/ 0.10.")
        @DecimalMax(value = "2000.00", message = "El límite máximo por transferencia es S/ 2,000.00.")
        @Digits(integer = 10, fraction = 2, message = "El monto debe tener máximo 2 decimales.")
        BigDecimal amount,

        @Size(max = 140, message = "El concepto no puede exceder los 140 caracteres.")
        String concept,

        @NotBlank(message = "El PIN transaccional es obligatorio.")
        @Pattern(regexp = "^\\d{4}$", message = "El PIN transaccional debe tener exactamente 4 dígitos.")
        String pin,

        @NotNull(message = "La clave de idempotencia es obligatoria.")
        UUID idempotencyKey
) {
}
