package com.session06_bai1.dto;

/**
 * DTO đại diện cho kết quả xử lý giao dịch chuyển khoản từ Core Banking.
 *
 * @param transactionId Mã giao dịch duy nhất (UUID / Transaction Ref ID)
 * @param status Trạng thái giao dịch (SUCCESS hoặc FAILED)
 * @param message Thông báo chi tiết kết quả xử lý
 */
public record TransferResponse(
        String transactionId,
        TransactionStatus status,
        String message
) {
    /**
     * Factory method tạo response thành công nhanh chóng.
     */
    public static TransferResponse success(String transactionId, String message) {
        return new TransferResponse(transactionId, TransactionStatus.SUCCESS, message);
    }

    /**
     * Factory method tạo response thất bại nhanh chóng.
     */
    public static TransferResponse failed(String transactionId, String message) {
        return new TransferResponse(transactionId, TransactionStatus.FAILED, message);
    }
}
