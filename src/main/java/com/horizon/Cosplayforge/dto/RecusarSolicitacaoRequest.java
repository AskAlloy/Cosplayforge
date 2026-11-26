package com.horizon.Cosplayforge.dto;

import jakarta.validation.constraints.Size;

// só se quiser
public record RecusarSolicitacaoRequest(
        @Size(max = 500, message = "O motivo pode ter até 500 caracteres")
        String motivo
) {}
