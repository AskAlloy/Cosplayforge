package com.horizon.Cosplayforge.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class CpfValidator implements ConstraintValidator<Cpf, String> {

    @Override
    public boolean isValid(String valor, ConstraintValidatorContext contexto) {
        // Vazio é problema do @NotBlank; aqui só julgamos o que foi preenchido (evita duas mensagens)
        return valor == null || valor.isBlank() || Cpfs.valido(valor);
    }
}