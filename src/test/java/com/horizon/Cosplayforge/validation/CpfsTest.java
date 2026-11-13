package com.horizon.Cosplayforge.validation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CpfsTest {

    @Test
    void aceitaCpfsValidos() {
        assertTrue(Cpfs.valido("52998224725"));
        assertTrue(Cpfs.valido("11144477735"));
    }

    @Test
    void recusaDigitoVerificadorErrado() {
        assertFalse(Cpfs.valido("52998224726")); // último dígito
        assertFalse(Cpfs.valido("52998224715")); // penúltimo dígito
        assertFalse(Cpfs.valido("12345678900"));
    }

    @Test
    void recusaSequenciasRepetidas() {
        for (char c = '0'; c <= '9'; c++) {
            assertFalse(Cpfs.valido(String.valueOf(c).repeat(11)));
        }
    }

    @Test
    void recusaFormatoErrado() {
        assertFalse(Cpfs.valido(null));
        assertFalse(Cpfs.valido(""));
        assertFalse(Cpfs.valido("123"));
        assertFalse(Cpfs.valido("529.982.247-25"));   // com máscara: o front tira antes de enviar
        assertFalse(Cpfs.valido("5299822472a"));
        assertFalse(Cpfs.valido("529982247250"));     // 12 dígitos
    }

}
