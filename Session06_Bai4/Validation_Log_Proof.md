# MINH CHỨNG LOG CONSOLE - CƠ CHẾ VALIDATION CHẶN ĐỨNG REQUEST LỖI (RikkeiPay)
---

## 1. Mục Đích

Tài liệu này tổng hợp **log console thực tế** từ lớp kiểm thử `TransferValidationTest` nhằm chứng minh cơ chế **Jakarta Bean Validation** tích hợp trong Java Record `TransferRequest` hoạt động chính xác, chặn đứng các yêu cầu giao dịch chuyển khoản vi phạm trước khi dữ liệu được gửi tới Core Banking.

---

## 2. Kịch Bản Kiểm Thử & Mã Nguồn Test

Lớp test `com.session06_bai1.dto.TransferValidationTest` thực thi 3 kịch bản:

1. **`testValidTransferRequest_Success`**: Gửi request với dữ liệu hợp lệ (Happy Path).
2. **`testInvalidTransferRequest_BlockedByValidation`**: Gửi request vi phạm 4 quy tắc dữ liệu (`senderAccountId` trống, `receiverAccountNumber` sai định dạng, `bankCode` không hỗ trợ, `amount` <= 10,000 VND).
3. **`testBoundaryAmount_10k_Blocked`**: Gửi request với số tiền đúng `10,000 VND` (Biên lỗi, yêu cầu phải `> 10,000 VND`).

---

## 3. Log Console Chạy Thực Tế (Raw Execution Logs)

Dưới đây là trích xuất log console thu thập từ lệnh chạy `./gradlew test --info`:

```text
BUILD SUCCESSFUL in 19s
4 actionable tasks: 4 executed

================================================================================
Kiểm thử Validation DTO Chuyển Khoản RikkeiPay > Gửi Request KHÔNG HỢP LỆ - Kiểm tra cơ chế Validation chặn đứng dữ liệu lỗi STANDARD_OUT
================================================================================
    ==========================================================================
    [TEST 2] GIẢ LẬP GỬI TRANSFER REQUEST KHÔNG HỢP LỆ (DỮ LIỆU SAI LỆCH)
    ==========================================================================
    Dữ liệu đầu vào lỗi: TransferRequest[senderAccountId=, receiverAccountNumber=ABC, bankCode=UNKNOWN_BANK, amount=5000.00, description=Chuyen tien loi]

    --------------------------------------------------------------------------
    >>> CẢNH BÁO: CƠ CHẾ VALIDATION ĐÃ CHẶN ĐỨNG REQUEST LỖI!
    Tổng số vi phạm dữ liệu (Constraint Violations): 4
    --------------------------------------------------------------------------
    [1] Trường dữ liệu: receiverAccountNumber     | Lỗi: Số tài khoản người nhận phải là dãy số từ 6 đến 20 chữ số
    [2] Trường dữ liệu: amount                    | Lỗi: Số tiền chuyển khoản phải lớn hơn 10,000 VND
    [3] Trường dữ liệu: bankCode                  | Lỗi: Mã ngân hàng nhận không nằm trong danh sách hợp lệ (VCB, TCB, MB, ACB, BIDV, CTG, VPB, TPB, STB, VIB)
    [4] Trường dữ liệu: senderAccountId           | Lỗi: ID tài khoản nguồn không được để trống
    --------------------------------------------------------------------------

================================================================================
Kiểm thử Validation DTO Chuyển Khoản RikkeiPay > Gửi Request với số tiền đúng 10,000 VND (Biên lỗi) STANDARD_OUT
================================================================================
    ==========================================================================
    [TEST 3] GIẢ LẬP GỬI TRANSFER REQUEST VỚI SỐ TIỀN ĐÚNG 10,000 VND (ĐIỀU KIỆN BIÊN)
    ==========================================================================
    Dữ liệu đầu vào: TransferRequest[senderAccountId=ACC-100293, receiverAccountNumber=9876543210, bankCode=TCB, amount=10000.00, description=Chuyen dung 10k]
    Số lượng lỗi Validation: 1
    >>> Chi tiết lỗi: amount - Số tiền chuyển khoản phải lớn hơn 10,000 VND
    >>> TRẠNG THÁI: CHẶN THÀNH CÔNG GIAO DỊCH BIÊN 10,000 VND!

================================================================================
Kiểm thử Validation DTO Chuyển Khoản RikkeiPay > Gửi Request HỢP LỆ (Happy Path) STANDARD_OUT
================================================================================
    ==========================================================================
    [TEST 1] GIẢ LẬP GỬI TRANSFER REQUEST HỢP LỆ
    ==========================================================================
    Dữ liệu đầu vào: TransferRequest[senderAccountId=ACC-100293, receiverAccountNumber=0123456789, bankCode=VCB, amount=50000.00, description=Chuyen tien mung sinh nhat]
    Số lượng lỗi Validation phát hiện: 0
    >>> TRẠNG THÁI: VALIDATION PASSED - Yêu cầu hợp lệ, sẵn sàng chuyển tới Core Banking!
```

---

## 4. Phân Tích Chi Tiết Các Trường Hợp Lỗi Bị Chặn

| STT | Trường Dữ Liệu Lỗi | Giá Trị Truyền Vào | Annotation Kiểm Tra | Thông Báo Lỗi Nhận Được | Đánh Giá |
| :---: | :--- | :--- | :--- | :--- | :---: |
| 1 | `senderAccountId` | `""` (Rỗng) | `@NotBlank` | ID tài khoản nguồn không được để trống | **CHẶN THÀNH CÔNG** |
| 2 | `receiverAccountNumber` | `"ABC"` | `@NotBlank` + `@Pattern` | Số tài khoản người nhận phải là dãy số từ 6 đến 20 chữ số | **CHẶN THÀNH CÔNG** |
| 3 | `bankCode` | `"UNKNOWN_BANK"` | `@ValidBankCode` | Mã ngân hàng nhận không nằm trong danh sách hợp lệ (VCB, TCB, MB, ACB, BIDV, CTG, VPB, TPB, STB, VIB) | **CHẶN THÀNH CÔNG** |
| 4 | `amount` | `5,000 VND` | `@DecimalMin(inclusive=false)` | Số tiền chuyển khoản phải lớn hơn 10,000 VND | **CHẶN THÀNH CÔNG** |
| 5 | `amount` (Biên) | `10,000 VND` | `@DecimalMin(inclusive=false)` | Số tiền chuyển khoản phải lớn hơn 10,000 VND | **CHẶN THÀNH CÔNG** |

---

## 5. Kết Luận

Cơ chế Validation được cài đặt trực tiếp trên Java Record `TransferRequest` bằng các Annotation chuẩn của Jakarta Bean Validation và Custom Annotation `@ValidBankCode` đã **chặn đứng 100% các request lỗi**, đảm bảo tính toàn vẹn và an toàn tuyệt đối cho hệ thống ngân hàng RikkeiPay.
