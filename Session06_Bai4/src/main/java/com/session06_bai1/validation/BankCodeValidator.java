package com.session06_bai1.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.Set;

/**
 * Lớp xử lý kiểm tra mã ngân hàng thuộc danh sách mã ngân hàng hợp lệ của hệ thống RikkeiPay.
 */
public class BankCodeValidator implements ConstraintValidator<ValidBankCode, String> {

    // Danh sách các mã ngân hàng hợp lệ kết nối với RikkeiPay Core Banking
    private static final Set<String> ALLOWED_BANK_CODES = Set.of(
            "VCB",  // Vietcombank
            "TCB",  // Techcombank
            "MB",   // MBBank
            "ACB",  // ACB
            "BIDV", // BIDV
            "CTG",  // VietinBank
            "VPB",  // VPBank
            "TPB",  // TPBank
            "STB",  // Sacombank
            "VIB"   // VIB
    );

    @Override
    public boolean isValid(String bankCode, ConstraintValidatorContext context) {
        if (bankCode == null || bankCode.trim().isEmpty()) {
            // Để @NotBlank xử lý việc kiểm tra null/rỗng nếu cần
            return true;
        }
        return ALLOWED_BANK_CODES.contains(bankCode.trim().toUpperCase());
    }
}
