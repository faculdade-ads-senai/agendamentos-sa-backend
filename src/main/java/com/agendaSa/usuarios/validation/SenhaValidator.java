package com.agendaSa.usuarios.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.nio.charset.StandardCharsets;

public class SenhaValidator implements ConstraintValidator<SenhaValida, String> {
    @Override
    public boolean isValid(String senha, ConstraintValidatorContext context) {
        return senha == null || (!senha.isBlank() && senha.length() >= 8 && senha.length() <= 72
                && senha.getBytes(StandardCharsets.UTF_8).length <= 72);
    }
}
