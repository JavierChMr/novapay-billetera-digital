package com.billetera.backend.dtos;

import jakarta.validation.constraints.NotNull;

public record FreezeTransfersRequest(
        @NotNull(message = "Indica si deseas congelar o habilitar los envíos salientes.")
        Boolean frozen
) {
}
