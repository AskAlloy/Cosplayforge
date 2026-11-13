package com.horizon.Cosplayforge.validation;

public final class Cpfs {

    private Cpfs() {}

    /** 11 dígitos, somente números, com os dois dígitos verificadores corretos. */
    public static boolean valido(String cpf) {
        if (cpf == null || !cpf.matches("\\d{11}")) {
            return false;
        }
        if (cpf.chars().distinct().count() == 1) {     // 000...0, 111...1 etc.
            return false;
        }
        return digito(cpf, 9) == cpf.charAt(9) - '0'
                && digito(cpf, 10) == cpf.charAt(10) - '0';
    }

    // Dígito verificador calculado sobre os primeiros 'tamanho' dígitos (pesos de tamanho+1 até 2)
    private static int digito(String cpf, int tamanho) {
        int soma = 0;
        for (int i = 0; i < tamanho; i++) {
            soma += (cpf.charAt(i) - '0') * (tamanho + 1 - i);
        }
        int resto = (soma * 10) % 11;
        return resto == 10 ? 0 : resto;
    }
}