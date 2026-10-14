package br.com.autosystem.commons.validacao;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// O BCrypt aceita senha de no maximo 72 BYTES (em UTF-8 uma letra com acento ocupa 2). O @Size conta
// caracteres, entao "ç" repetido 40 vezes (80 bytes) passava nele e quebrava ao gerar o hash.
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = SenhaBcryptValidator.class)
public @interface SenhaBcrypt {

    int BYTES_MAXIMOS = 72;

    String message() default "A senha deve ter no máximo 72 caracteres (letras com acento contam como dois).";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
