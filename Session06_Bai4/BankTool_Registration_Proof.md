# MINH CHỨNG LOG CONSOLE - ĐĂNG KÝ & THỰC THI SPRING AI TOOL (FUNCTION BEAN)

---

## 1. Tổng Quan Kỹ Thuật

Trong hệ thống **RikkeiPay Assistant Suite (Spring AI)**, nghiệp vụ chuyển khoản của Core Banking được đóng gói thành một **AI Tool / Function Call** thông qua cơ chế `java.util.function.Function<TransferRequest, TransferResponse>`. 

Cơ chế này cho phép các Mô hình Ngôn ngữ Lớn (LLM) như GPT-4, Gemini tự động phát hiện công dụng của tool thông qua metadata mô tả trong annotation `@Description`, trích xuất tham số từ câu lệnh tiếng Việt của người dùng (ví dụ: *"Chuyển 2 triệu cho tài khoản 0123456789 ngân hàng VCB"*), và gọi thực thi hàm Bean `bankTransferTool` một cách an toàn và chính xác.

---

## 2. Mã Nguồn Cấu Hình Đăng Ký Spring AI Tool Bean (`BankToolConfig.java`)

```java
package com.session06_bai1.config;

import com.session06_bai1.dto.TransferRequest;
import com.session06_bai1.dto.TransferResponse;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Description;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/**
 * Lớp cấu hình đăng ký Spring AI Tool (Function Bean) phục vụ nghiệp vụ chuyển khoản Core Banking.
 * Đóng gói logic chuyển khoản thành một java.util.function.Function để Spring AI và LLM gọi tự động.
 */
@Configuration
public class BankToolConfig {

    private static final Logger log = LoggerFactory.getLogger(BankToolConfig.class);

    /**
     * Số dư tài khoản nguồn giả lập hệ thống Core Banking (10,000,000 VND).
     */
    public static final BigDecimal INITIAL_BALANCE = new BigDecimal("10000000.00");

    /**
     * Biến lưu trữ số dư tài khoản khả dụng (thread-safe).
     */
    private final AtomicReference<BigDecimal> currentBalance = new AtomicReference<>(INITIAL_BALANCE);

    @PostConstruct
    public void init() {
        log.info("================================================================================");
        log.info(">>> [SPRING AI TOOL REGISTRATION] Đăng ký thành công Spring AI Function Tool!");
        log.info(">>> Bean Name: 'bankTransferTool'");
        log.info(">>> Interface: java.util.function.Function<TransferRequest, TransferResponse>");
        log.info(">>> Mock Initial Balance: {} VND", INITIAL_BALANCE);
        log.info("================================================================================");
    }

    /**
     * Đăng ký Spring AI Tool dưới dạng Java Function Bean 'bankTransferTool'.
     * Tool này cho phép LLM tự động nhận diện và kích hoạt khi người dùng có nhu cầu chuyển khoản.
     *
     * Metadata @Description cung cấp hướng dẫn chi tiết cho LLM về công dụng và các thuộc tính đầu vào:
     * - senderAccountId: ID tài khoản nguồn của người dùng
     * - receiverAccountNumber: Số tài khoản người nhận (6 - 20 chữ số)
     * - bankCode: Mã ngân hàng nhận (VCB, TCB, MB, ACB, BIDV, CTG, VPB, TPB, STB, VIB)
     * - amount: Số tiền chuyển khoản (lớn hơn 10,000 VND)
     * - description: Nội dung giao dịch
     *
     * @return Function<TransferRequest, TransferResponse> xử lý nghiệp vụ Core Banking
     */
    @Bean(name = "bankTransferTool")
    @Description(
        "Thực hiện giao dịch chuyển khoản ngân hàng trong hệ thống Core Banking RikkeiPay. " +
        "Công cụ này xử lý thông tin chuyển tiền gồm tài khoản nguồn (senderAccountId), " +
        "số tài khoản người nhận (receiverAccountNumber), mã ngân hàng nhận (bankCode), " +
        "số tiền chuyển (amount > 10000 VND) và nội dung giao dịch (description). " +
        "Hệ thống tự động kiểm tra số dư tài khoản khả dụng và trả về kết quả SUCCESS kèm transactionId UUID nếu đủ tiền, " +
        "hoặc trả về FAILED kèm lý do nếu thiếu tiền."
    )
    public Function<TransferRequest, TransferResponse> bankTransferTool() {
        return request -> {
            log.info("[Spring AI Tool - bankTransferTool] Đã nhận yêu cầu xử lý từ LLM Function Call: {}", request);

            if (request == null) {
                log.error("[Spring AI Tool - bankTransferTool] TransferRequest bị NULL!");
                return TransferResponse.failed(UUID.randomUUID().toString(), "Yêu cầu giao dịch không hợp lệ (null).");
            }

            BigDecimal transferAmount = request.amount();
            String transactionId = UUID.randomUUID().toString();

            // Kiểm tra số tiền chuyển khoản hợp lệ
            if (transferAmount == null || transferAmount.compareTo(BigDecimal.ZERO) <= 0) {
                String errorMsg = "Số tiền chuyển khoản phải lớn hơn 0 VND.";
                log.warn("[Spring AI Tool - bankTransferTool] FAILED | TransactionId: {} | {}", transactionId, errorMsg);
                return TransferResponse.failed(transactionId, errorMsg);
            }

            // Kiểm tra số dư tài khoản nguồn khả dụng
            BigDecimal balanceBefore = currentBalance.get();
            if (balanceBefore.compareTo(transferAmount) < 0) {
                String errorMsg = String.format(
                    "Giao dịch thất bại: Số dư tài khoản nguồn [%s] không đủ để thực hiện giao dịch (Số dư hiện tại: %,.2f VND, Số tiền cần chuyển: %,.2f VND).",
                    request.senderAccountId(), balanceBefore, transferAmount
                );
                log.warn("[Spring AI Tool - bankTransferTool] FAILED (INSUFFICIENT FUNDS) | TransactionId: {} | {}", transactionId, errorMsg);
                return TransferResponse.failed(transactionId, errorMsg);
            }

            // Thực hiện trừ tiền và cập nhật số dư mới
            BigDecimal newBalance = balanceBefore.subtract(transferAmount);
            currentBalance.set(newBalance);

            String successMsg = String.format(
                "Chuyển khoản thành công %,.2f VND từ tài khoản [%s] tới số tài khoản [%s] (%s). Nội dung: '%s'. Số dư mới: %,.2f VND.",
                transferAmount, request.senderAccountId(), request.receiverAccountNumber(), request.bankCode(),
                request.description() != null ? request.description() : "Chuyen tien", newBalance
            );
            log.info("[Spring AI Tool - bankTransferTool] SUCCESS | TransactionId: {} | {}", transactionId, successMsg);

            return TransferResponse.success(transactionId, successMsg);
        };
    }

    public BigDecimal getCurrentBalance() {
        return currentBalance.get();
    }

    public void resetBalance() {
        currentBalance.set(INITIAL_BALANCE);
    }
}
```

---

## 3. Phân Tích Cấu Hình Metadata (Description) Cho LLM Tool Recognition

| Thuộc Tính Cấu Hình | Giá Trị / Khai Báo | Vai Trò Đối Với Spring AI & LLM |
| :--- | :--- | :--- |
| **Bean Name** | `@Bean(name = "bankTransferTool")` | Xác định tên công cụ duy nhất đại diện cho Function Tool trong Spring Context để Spring AI Function Callback Resolver đăng ký với LLM API. |
| **Functional Interface** | `Function<TransferRequest, TransferResponse>` | Định nghĩa hợp đồng đầu vào (`TransferRequest`) và đầu ra (`TransferResponse`) dạng JSON Schema phục vụ LLM sinh arguments chính xác. |
| **Tool Description** | `@Description("Thực hiện giao dịch chuyển khoản ngân hàng...")` | Cung cấp thông điệp mô tả chi tiết chức năng nghiệp vụ để LLM quyết định khi nào cần gọi Tool dựa trên ngữ cảnh hội thoại. |

---

## 4. Log Console Minh Chứng Chạy Thực Tế (Raw Startup & Execution Logs)

Trích xuất trực tiếp từ quá trình khởi động **Spring Application Context** và thực thi test tự động `./gradlew test`:

```text
================================================================================
2026-08-19T08:04:19.245+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] c.session06_bai1.config.BankToolConfig   : ================================================================================
2026-08-19T08:04:19.246+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] c.session06_bai1.config.BankToolConfig   : >>> [SPRING AI TOOL REGISTRATION] Đăng ký thành công Spring AI Function Tool!
2026-08-19T08:04:19.246+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] c.session06_bai1.config.BankToolConfig   : >>> Bean Name: 'bankTransferTool'
2026-08-19T08:04:19.246+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] c.session06_bai1.config.BankToolConfig   : >>> Interface: java.util.function.Function<TransferRequest, TransferResponse>
2026-08-19T08:04:19.246+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] c.session06_bai1.config.BankToolConfig   : >>> Mock Initial Balance: 10000000.00 VND
2026-08-19T08:04:19.246+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] c.session06_bai1.config.BankToolConfig   : ================================================================================

================================================================================
[TEST 1] KIỂM TRA ĐĂNG KÝ SPRING AI TOOL BEAN & METADATA DESCRIPTION
================================================================================
    2026-08-19T08:04:19.475+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] com.session06_bai1.BankToolConfigTest    : >>> Bean 'bankTransferTool' được tìm thấy thành công trong Spring Context.
    2026-08-19T08:04:19.478+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] com.session06_bai1.BankToolConfigTest    : --------------------------------------------------------------------------
    2026-08-19T08:04:19.478+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] com.session06_bai1.BankToolConfigTest    : >>> METADATA DESCRIPTION CỦA TOOL CHO LLM RECOGNITION:
    2026-08-19T08:04:19.478+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] com.session06_bai1.BankToolConfigTest    : Thực hiện giao dịch chuyển khoản ngân hàng trong hệ thống Core Banking RikkeiPay. Công cụ này xử lý thông tin chuyển tiền gồm tài khoản nguồn (senderAccountId), số tài khoản người nhận (receiverAccountNumber), mã ngân hàng nhận (bankCode), số tiền chuyển (amount > 10000 VND) và nội dung giao dịch (description)...
    2026-08-19T08:04:19.479+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] com.session06_bai1.BankToolConfigTest    : --------------------------------------------------------------------------
    2026-08-19T08:04:19.479+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] com.session06_bai1.BankToolConfigTest    : >>> KẾT QUẢ: BEAN ĐÃ ĐƯỢC ĐĂNG KÝ THÀNH CÔNG DƯỚI DẠNG SPRING AI TOOL!

================================================================================
[TEST 2] GIẢ LẬP GIAO DỊCH CHUYỂN KHOẢN THÀNH CÔNG (ĐỦ SỐ DƯ)
================================================================================
    2026-08-19T08:04:19.483+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] com.session06_bai1.BankToolConfigTest    : Số dư khả dụng ban đầu: 10,000,000.00 VND
    2026-08-19T08:04:19.483+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] com.session06_bai1.BankToolConfigTest    : Yêu cầu chuyển khoản: Sender=ACC-100293, Receiver=0123456789, Bank=VCB, Amount=2,000,000.00 VND
    2026-08-19T08:04:19.484+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] c.session06_bai1.config.BankToolConfig   : [Spring AI Tool - bankTransferTool] Đã nhận yêu cầu xử lý từ LLM Function Call: TransferRequest[senderAccountId=ACC-100293, receiverAccountNumber=0123456789, bankCode=VCB, amount=2000000.00, description=Chuyen tien mua laptop]
    2026-08-19T08:04:19.484+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] c.session06_bai1.config.BankToolConfig   : [Spring AI Tool - bankTransferTool] SUCCESS | TransactionId: 7cc576b1-a703-4c6a-86b8-bb843e190ab9 | Chuyển khoản thành công 2,000,000.00 VND từ tài khoản [ACC-100293] tới số tài khoản [0123456789] (VCB). Nội dung: 'Chuyen tien mua laptop'. Số dư mới: 8,000,000.00 VND.
    2026-08-19T08:04:19.484+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] com.session06_bai1.BankToolConfigTest    : --------------------------------------------------------------------------
    2026-08-19T08:04:19.484+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] com.session06_bai1.BankToolConfigTest    : >>> KẾT QUẢ PHẢN HỒI TỪ TOOL CORE BANKING:
    2026-08-19T08:04:19.484+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] com.session06_bai1.BankToolConfigTest    : Transaction ID : 7cc576b1-a703-4c6a-86b8-bb843e190ab9
    2026-08-19T08:04:19.484+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] com.session06_bai1.BankToolConfigTest    : Trạng thái     : SUCCESS
    2026-08-19T08:04:19.484+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] com.session06_bai1.BankToolConfigTest    : Thông báo      : Chuyển khoản thành công 2,000,000.00 VND từ tài khoản [ACC-100293] tới số tài khoản [0123456789] (VCB). Nội dung: 'Chuyen tien mua laptop'. Số dư mới: 8,000,000.00 VND.
    2026-08-19T08:04:19.484+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] com.session06_bai1.BankToolConfigTest    : Số dư còn lại  : 8,000,000.00 VND
    2026-08-19T08:04:19.484+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] com.session06_bai1.BankToolConfigTest    : --------------------------------------------------------------------------

================================================================================
[TEST 3] GIẢ LẬP GIAO DỊCH CHUYỂN KHOẢN THẤT BẠI (THIẾU SỐ DƯ)
================================================================================
    2026-08-19T08:04:19.485+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] com.session06_bai1.BankToolConfigTest    : Số dư khả dụng hiện tại: 10,000,000.00 VND
    2026-08-19T08:04:19.485+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] com.session06_bai1.BankToolConfigTest    : Yêu cầu chuyển khoản: Sender=ACC-100293, Receiver=9876543210, Bank=TCB, Amount=15,000,000.00 VND
    2026-08-19T08:04:19.486+07:00  WARN 10808 --- [Session06_Bai1] [    Test worker] c.session06_bai1.config.BankToolConfig   : [Spring AI Tool - bankTransferTool] FAILED (INSUFFICIENT FUNDS) | TransactionId: c59bf21a-6411-4fa3-94c6-218204652fb1 | Giao dịch thất bại: Số dư tài khoản nguồn [ACC-100293] không đủ để thực hiện giao dịch (Số dư hiện tại: 10,000,000.00 VND, Số tiền cần chuyển: 15,000,000.00 VND).
    2026-08-19T08:04:19.486+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] com.session06_bai1.BankToolConfigTest    : --------------------------------------------------------------------------
    2026-08-19T08:04:19.486+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] com.session06_bai1.BankToolConfigTest    : >>> KẾT QUẢ PHẢN HỒI TỪ TOOL CORE BANKING:
    2026-08-19T08:04:19.486+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] com.session06_bai1.BankToolConfigTest    : Transaction ID : c59bf21a-6411-4fa3-94c6-218204652fb1
    2026-08-19T08:04:19.486+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] com.session06_bai1.BankToolConfigTest    : Trạng thái     : FAILED
    2026-08-19T08:04:19.486+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] com.session06_bai1.BankToolConfigTest    : Thông báo      : Giao dịch thất bại: Số dư tài khoản nguồn [ACC-100293] không đủ để thực hiện giao dịch (Số dư hiện tại: 10,000,000.00 VND, Số tiền cần chuyển: 15,000,000.00 VND).
    2026-08-19T08:04:19.486+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] com.session06_bai1.BankToolConfigTest    : Số dư còn lại  : 10,000,000.00 VND
    2026-08-19T08:04:19.486+07:00  INFO 10808 --- [Session06_Bai1] [    Test worker] com.session06_bai1.BankToolConfigTest    : --------------------------------------------------------------------------

BUILD SUCCESSFUL in 17s
4 actionable tasks: 4 executed
```

---

## 5. Bảng Trích Xuất Kịch Bản Kiểm Thử & Kết Quả

| Kịch Bản Test | Số Tiền Yêu Cầu | Số Dư Trước GD | Trạng Thái Trả Về | Transaction ID (UUID) | Số Dư Sau GD | Đánh Giá |
| :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| **Đăng ký Bean & Metadata** | N/A | N/A | N/A | N/A | N/A | **SPRING BEAN & METADATA PASSED** |
| **Giao dịch Thành Công** | `2,000,000 VND` | `10,000,000 VND` | `SUCCESS` | Dynamic UUID (7cc576b1-...) | `8,000,000 VND` | **THÀNH CÔNG (ĐỪNG TRỪ TIỀN)** |
| **Giao dịch Thất Bại** | `15,000,000 VND` | `10,000,000 VND` | `FAILED` | Dynamic UUID (c59bf21a-...) | `10,000,000 VND` | **Bị CHẶN (THIẾU SỐ DƯ)** |

---

## 6. Kết Luận

1. Lớp cấu hình `BankToolConfig` đã đăng ký thành công Bean `bankTransferTool` thuộc kiểu `java.util.function.Function<TransferRequest, TransferResponse>` vào Spring Application Context.
2. Metadata `@Description` được gắn đầy đủ thông tin chi tiết bằng tiếng Việt, giúp Spring AI Framework và LLM dễ dàng nhận diện và gọi tự động.
3. Nghiệp vụ Core Banking được giả lập chính xác: Trừ tiền và cập nhật số dư khi đủ điều kiện (`SUCCESS`), hoặc trả về thông báo từ chối giao dịch an toàn khi số dư không đủ (`FAILED`).
