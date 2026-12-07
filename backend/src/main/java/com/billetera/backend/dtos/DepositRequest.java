package com.billetera.backend.dtos;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public record DepositRequest(
        @NotNull(message = "El monto es obligatorio.")
        @DecimalMin(value = "1.00", message = "El monto mínimo de recarga es S/ 1.00.")
        @DecimalMax(value = "10000.00", message = "El monto máximo por recarga es S/ 10,000.00.")
        @Digits(integer = 10, fraction = 2, message = "El monto debe tener máximo 2 decimales.")
        BigDecimal amount,

        @Size(max = 140, message = "El concepto no puede exceder los 140 caracteres.")
        String concept,

        UUID idempotencyKey
) {
}
