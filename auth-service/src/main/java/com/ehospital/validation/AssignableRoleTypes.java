package com.ehospital.validation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import com.ehospital.domain.enums.RoleTypes;

/**
 * Use on {@link String} {@code role} fields: value must be a valid {@link RoleTypes} name (case-insensitive).
 * By default {@link RoleTypes#PLATFORM_ADMIN} is excluded; add more via {@link #excluded()}.
 */
@Documented
@Constraint(validatedBy = AssignableRoleTypesValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface AssignableRoleTypes {

    String message() default "This role cannot be assigned";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    /** Role enum constants that clients must not send for this endpoint. */
    RoleTypes[] excluded() default { RoleTypes.PLATFORM_ADMIN };
}
