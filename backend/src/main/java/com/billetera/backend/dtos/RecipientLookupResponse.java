package com.billetera.backend.dtos;

public record RecipientLookupResponse(
        String fullName,
        String accountNumber,
        String phone
) {
}
