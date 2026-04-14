package com.ehospital.validation;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import com.ehospital.domain.enums.RoleTypes;

/**
 * Validates a string role name: must parse to {@link RoleTypes} and must not be in {@link AssignableRoleTypes#excluded()}.
 * Use on {@link String} fields so invalid client values are rejected by Bean Validation (400) instead of Jackson (500).
 */
public class AssignableRoleTypesValidator implements ConstraintValidator<AssignableRoleTypes, String> {

    private Set<RoleTypes> excluded;

    @Override
    public void initialize(AssignableRoleTypes annotation) {
        excluded = EnumSet.copyOf(Arrays.asList(annotation.excluded()));
    }

    private String assignableRoleNamesList() {
        return Arrays.stream(RoleTypes.values())
                .filter(r -> !excluded.contains(r))
                .map(Enum::name)
                .sorted()
                .collect(Collectors.joining(", "));
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isBlank()) {
            return true;
        }
        String trimmed = value.trim();
        RoleTypes role;
        try {
            role = RoleTypes.valueOf(trimmed.toUpperCase());
        } catch (IllegalArgumentException ex) {
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(
                            "\"" + trimmed + "\" is not a valid role. Please send one of: "
                                            + assignableRoleNamesList()
                                            + ".")
                    .addConstraintViolation();
            return false;
        }
        if (excluded.contains(role)) {
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(
                            role.name()
                                            + " cannot be assigned with this request. Please use one of: "
                                            + assignableRoleNamesList()
                                            + ".")
                    .addConstraintViolation();
            return false;
        }
        return true;
    }
}
