package com.billetera.backend.dtos;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record TransactionResponse(
        UUID id,
        String operationCode,
        UUID idempotencyKey,
        String type,
        String direction,
        String status,
        BigDecimal amount,
        String currency,
        String concept,
        String counterpartyName,
        String counterpartyAccount,
        String counterpartyPhone,
        String senderName,
        String senderAccount,
        String receiverName,
        String receiverAccount,
        LocalDateTime createdAt,
        BigDecimal resultingBalance
) {
}
