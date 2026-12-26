package com.challenge.customers.dto.request;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = CustomerUpdateValidator.class)
public @interface ValidCustomerUpdate {

    String message() default "Invalid customer update request";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
