package com.session06_bai1.dto;

/**
 * DTO đóng gói phản hồi API chuẩn (Standard API Response Wrapper) cho RikkeiPay Banking Agent.
 *
 * @param <T> Kiểu dữ liệu của payload trả về
 * @param status Mã trạng thái HTTP Response (ví dụ: 200, 400, 500)
 * @param message Thông điệp kết quả xử lý
 * @param data Dữ liệu phản hồi chi tiết từ hệ thống/LLM
 * @param timestamp Thời điểm trả về phản hồi (Epoch milliseconds)
 */
public record ApiResponse<T>(
        int status,
        String message,
        T data,
        long timestamp
) {
    /**
     * Phân tạo Response thành công với thông điệp mặc định.
     */
    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(200, "Xử lý yêu cầu thành công", data, System.currentTimeMillis());
    }

    /**
     * Phân tạo Response thành công với thông điệp tùy chỉnh.
     */
    public static <T> ApiResponse<T> success(String message, T data) {
        return new ApiResponse<>(200, message, data, System.currentTimeMillis());
    }

    /**
     * Phân tạo Response lỗi với mã trạng thái và thông điệp lỗi.
     */
    public static <T> ApiResponse<T> error(int status, String message) {
        return new ApiResponse<>(status, message, null, System.currentTimeMillis());
    }
}
