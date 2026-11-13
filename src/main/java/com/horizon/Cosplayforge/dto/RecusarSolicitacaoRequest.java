package com.horizon.Cosplayforge.dto;

import jakarta.validation.constraints.Size;

/** Motivo é opcional; o corpo da requisição inteiro também pode ser omitido. */
public record RecusarSolicitacaoRequest(
        @Size(max = 500, message = "O motivo pode ter até 500 caracteres")
        String motivo
) {}
