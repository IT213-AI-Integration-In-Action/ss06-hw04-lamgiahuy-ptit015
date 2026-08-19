package com.session06_bai1.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Kiểm thử Validation DTO Chuyển Khoản RikkeiPay")
class TransferValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            validator = factory.getValidator();
        }
    }

    @Test
    @DisplayName("Gửi Request HỢP LỆ (Happy Path) - Không có lỗi Validation")
    void testValidTransferRequest_Success() {
        System.out.println("==========================================================================");
        System.out.println("[TEST 1] GIẢ LẬP GỬI TRANSFER REQUEST HỢP LỆ");
        System.out.println("==========================================================================");

        TransferRequest validRequest = new TransferRequest(
                "ACC-100293",
                "0123456789",
                "VCB",
                new BigDecimal("50000.00"),
                "Chuyen tien mung sinh nhat"
        );

        Set<ConstraintViolation<TransferRequest>> violations = validator.validate(validRequest);

        System.out.println("Dữ liệu đầu vào: " + validRequest);
        System.out.println("Số lượng lỗi Validation phát hiện: " + violations.size());

        assertTrue(violations.isEmpty(), "Request hợp lệ không được có lỗi validation nào");
        System.out.println(">>> TRẠNG THÁI: VALIDATION PASSED - Yêu cầu hợp lệ, sẵn sàng chuyển tới Core Banking!\n");
    }

    @Test
    @DisplayName("Gửi Request KHÔNG HỢP LỆ - Kiểm tra cơ chế Validation chặn đứng dữ liệu lỗi")
    void testInvalidTransferRequest_BlockedByValidation() {
        System.out.println("==========================================================================");
        System.out.println("[TEST 2] GIẢ LẬP GỬI TRANSFER REQUEST KHÔNG HỢP LỆ (DỮ LIỆU SAI LỆCH)");
        System.out.println("==========================================================================");

        // Request cố tình vi phạm tất cả các quy tắc Validation:
        // 1. senderAccountId = "" (Blank)
        // 2. receiverAccountNumber = "ABC" (Sai định dạng số tài khoản - chứa chữ cái, ít hơn 6 ký tự)
        // 3. bankCode = "UNKNOWN_BANK" (Không nằm trong danh sách ngân hàng hợp lệ)
        // 4. amount = 5000 (Nhỏ hơn hoặc bằng 10,000 VND)
        TransferRequest invalidRequest = new TransferRequest(
                "",                             // senderAccountId trống
                "ABC",                          // receiverAccountNumber không hợp lệ
                "UNKNOWN_BANK",                 // bankCode không hợp lệ
                new BigDecimal("5000.00"),      // amount <= 10,000 VND
                "Chuyen tien loi"
        );

        System.out.println("Dữ liệu đầu vào lỗi: " + invalidRequest);

        Set<ConstraintViolation<TransferRequest>> violations = validator.validate(invalidRequest);

        System.out.println("\n--------------------------------------------------------------------------");
        System.out.println(">>> CẢNH BÁO: CƠ CHẾ VALIDATION ĐÃ CHẶN ĐỨNG REQUEST LỖI!");
        System.out.println("Tổng số vi phạm dữ liệu (Constraint Violations): " + violations.size());
        System.out.println("--------------------------------------------------------------------------");

        int index = 1;
        for (ConstraintViolation<TransferRequest> violation : violations) {
            System.out.printf("[%d] Trường dữ liệu: %-25s | Lỗi: %s%n",
                    index++,
                    violation.getPropertyPath(),
                    violation.getMessage());
        }
        System.out.println("--------------------------------------------------------------------------\n");

        assertFalse(violations.isEmpty(), "Validation phải chặn đứng các dữ liệu vi phạm");
        assertTrue(violations.size() >= 4, "Phải phát hiện ít nhất 4 vi phạm dữ liệu");
    }

    @Test
    @DisplayName("Gửi Request với số tiền đúng 10,000 VND (Biên lỗi) - Phải bị chặn vì yêu cầu > 10,000 VND")
    void testBoundaryAmount_10k_Blocked() {
        System.out.println("==========================================================================");
        System.out.println("[TEST 3] GIẢ LẬP GỬI TRANSFER REQUEST VỚI SỐ TIỀN ĐÚNG 10,000 VND (ĐIỀU KIỆN BIÊN)");
        System.out.println("==========================================================================");

        TransferRequest exact10kRequest = new TransferRequest(
                "ACC-100293",
                "9876543210",
                "TCB",
                new BigDecimal("10000.00"), // Đúng 10,000 VND (Cần phải > 10,000 VND)
                "Chuyen dung 10k"
        );

        Set<ConstraintViolation<TransferRequest>> violations = validator.validate(exact10kRequest);

        System.out.println("Dữ liệu đầu vào: " + exact10kRequest);
        System.out.println("Số lượng lỗi Validation: " + violations.size());

        for (ConstraintViolation<TransferRequest> violation : violations) {
            System.out.println(">>> Chi tiết lỗi: " + violation.getPropertyPath() + " - " + violation.getMessage());
        }

        assertFalse(violations.isEmpty(), "Số tiền đúng 10,000 VND không đạt điều kiện > 10,000 VND");
        assertEquals(1, violations.size());
        System.out.println(">>> TRẠNG THÁI: CHẶN THÀNH CÔNG GIAO DỊCH BIÊN 10,000 VND!\n");
    }
}
