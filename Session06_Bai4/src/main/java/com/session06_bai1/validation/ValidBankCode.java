package com.session06_bai1.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.ElementType.PARAMETER;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

/**
 * Custom annotation kiểm tra mã ngân hàng nhận có hợp lệ trong hệ thống hay không.
 */
@Target({FIELD, PARAMETER})
@Retention(RUNTIME)
@Constraint(validatedBy = BankCodeValidator.class)
@Documented
public @interface ValidBankCode {

    String message() default "Mã ngân hàng nhận không hợp lệ hoặc không nằm trong danh sách hỗ trợ";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
