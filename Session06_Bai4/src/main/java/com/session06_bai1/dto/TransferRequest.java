package com.session06_bai1.dto;

import com.session06_bai1.validation.ValidBankCode;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * DTO đại diện cho yêu cầu chuyển khoản ngân hàng (RikkeiPay Assistant Suite).
 * Sử dụng Java Record và Jakarta Bean Validation để đảm bảo an toàn dữ liệu đầu vào.
 *
 * @param senderAccountId ID tài khoản nguồn của người dùng đang đăng nhập
 * @param receiverAccountNumber Số tài khoản người nhận (6 - 20 chữ số)
 * @param bankCode Mã ngân hàng nhận (phải thuộc danh sách hợp lệ)
 * @param amount Số tiền chuyển khoản (phải > 10,000 VND, kiểu BigDecimal)
 * @param description Nội dung giao dịch chuyển khoản (tối đa 255 ký tự)
 */
public record TransferRequest(
        @NotBlank(message = "ID tài khoản nguồn không được để trống")
        String senderAccountId,

        @NotBlank(message = "Số tài khoản người nhận không được để trống")
        @Pattern(regexp = "^[0-9]{6,20}$", message = "Số tài khoản người nhận phải là dãy số từ 6 đến 20 chữ số")
        String receiverAccountNumber,

        @NotBlank(message = "Mã ngân hàng nhận không được để trống")
        @ValidBankCode(message = "Mã ngân hàng nhận không nằm trong danh sách hợp lệ (VCB, TCB, MB, ACB, BIDV, CTG, VPB, TPB, STB, VIB)")
        String bankCode,

        @NotNull(message = "Số tiền chuyển khoản không được để trống")
        @DecimalMin(value = "10000.00", inclusive = false, message = "Số tiền chuyển khoản phải lớn hơn 10,000 VND")
        BigDecimal amount,

        @Size(max = 255, message = "Nội dung chuyển khoản không được vượt quá 255 ký tự")
        String description
) {
}
