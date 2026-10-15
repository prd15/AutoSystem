package br.com.autosystem.commons.validacao;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.nio.charset.StandardCharsets;

public class SenhaBcryptValidator implements ConstraintValidator<SenhaBcrypt, String> {

    // Nulo passa: quem cobra o preenchimento e o @NotBlank.
    @Override
    public boolean isValid(String senha, ConstraintValidatorContext contexto) {
        return cabeNoBcrypt(senha);
    }

    public static boolean cabeNoBcrypt(String senha) {
        return senha == null || senha.getBytes(StandardCharsets.UTF_8).length <= SenhaBcrypt.BYTES_MAXIMOS;
    }
}
