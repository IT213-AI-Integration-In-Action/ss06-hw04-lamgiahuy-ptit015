# MINH CHỨNG THỰC THI REST API & KÍCH HOẠT TOOL CALLING (BÀI 3)

---

## 1. Tổng Quan Kỹ Thuật

Trong phân hệ **RikkeiPay Assistant Suite (Spring AI)**, **`BankingAgentController`** đóng vai trò là điểm tiếp nhận HTTP Endpoint (`/api/v1/agent/chat`). Controller nhận vào câu lệnh ngôn ngữ tự nhiên từ người dùng cuối, chuyển tiếp qua **`ChatClient`** của Spring AI, đồng thời đăng ký **Spring AI Function Bean (`bankTransferTool`)** để LLM tự động nhận diện và gọi thực thi khi có yêu cầu chuyển tiền.

### Luồng Xử Lý Chi Tiết:
1. **Client Request**: Người dùng gửi HTTP Request (GET/POST) kèm câu lệnh văn bản tự nhiên qua tham số `prompt`.
2. **Spring AI ChatClient**: Tiếp nhận `prompt`, bổ sung System Prompt và đăng ký `bankTransferTool` vào luồng gọi hàm (`.defaultFunctions("bankTransferTool")` / `.functions("bankTransferTool")`).
3. **LLM Function Calling**: LLM (OpenRouter/Gemini) tự động phân tích ngữ cảnh, trích xuất các tham số chuyển khoản (`senderAccountId`, `receiverAccountNumber`, `bankCode`, `amount`, `description`), và trả về lệnh gọi Function Tool.
4. **Core Banking Tool Execution**: Bean `bankTransferTool` thuộc kiểu `Function<TransferRequest, TransferResponse>` được kích hoạt: kiểm tra số dư khả dụng, thực hiện trừ tiền và cập nhật số dư mới.
5. **API Response Standardization**: Phản hồi cuối cùng từ LLM được đóng gói vào DTO `ApiResponse<T>` JSON chuẩn bao gồm: `status`, `message`, `data`, và `timestamp`.

---

## 2. Mã Nguồn Java Hoàn Chỉnh

### 2.1. Standard API Response Wrapper (`ApiResponse.java`)

```java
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
```

---

### 2.2. Spring REST Controller (`BankingAgentController.java`)

```java
package com.session06_bai1.controller;

import com.session06_bai1.dto.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Spring REST Controller tiếp nhận yêu cầu từ người dùng, tương tác với Spring AI ChatClient,
 * tự động kích hoạt Tool Calling ('bankTransferTool') và trả về kết quả JSON chuẩn.
 */
@RestController
@RequestMapping("/api/v1/agent")
public class BankingAgentController {

    private static final Logger log = LoggerFactory.getLogger(BankingAgentController.class);

    private final ChatClient chatClient;

    /**
     * Tích hợp ChatClient qua Dependency Injection và đăng ký Tool 'bankTransferTool' vào luồng xử lý.
     *
     * @param chatClientBuilder Builder từ Spring AI Autoconfiguration
     */
    public BankingAgentController(ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder
                .defaultSystem(
                        "Bạn là Trợ lý ảo Ngân hàng thông minh RikkeiPay Assistant. " +
                        "Khi người dùng yêu cầu thực hiện giao dịch chuyển khoản, " +
                        "bạn BẮT BUỘC phải kích hoạt công cụ 'bankTransferTool' để xử lý giao dịch vào hệ thống Core Banking. " +
                        "Sau khi công cụ thực thi xong, hãy tổng hợp kết quả phản hồi cho người dùng chi tiết, lịch sự và rõ ràng."
                )
                .defaultFunctions("bankTransferTool")
                .build();
    }

    /**
     * Endpoint HTTP GET /api/v1/agent/chat nhận câu lệnh của người dùng qua query parameter 'prompt'.
     *
     * @param prompt Tin nhắn/câu lệnh tự nhiên của người dùng
     * @return Response API JSON chuẩn
     */
    @GetMapping("/chat")
    public ResponseEntity<ApiResponse<String>> chatGet(@RequestParam("prompt") String prompt) {
        return processChatRequest(prompt);
    }

    /**
     * Endpoint HTTP POST /api/v1/agent/chat nhận câu lệnh của người dùng qua request parameter 'prompt'.
     *
     * @param prompt Tin nhắn/câu lệnh tự nhiên của người dùng
     * @return Response API JSON chuẩn
     */
    @PostMapping("/chat")
    public ResponseEntity<ApiResponse<String>> chatPost(@RequestParam("prompt") String prompt) {
        return processChatRequest(prompt);
    }

    /**
     * Xử lý luồng giao tiếp với ChatClient, tự động gọi Tool và trả về API Response JSON chuẩn.
     *
     * @param prompt Yêu cầu từ người dùng
     * @return ResponseEntity chứa ApiResponse<String>
     */
    private ResponseEntity<ApiResponse<String>> processChatRequest(String prompt) {
        log.info("================================================================================");
        log.info("[REST API - BankingAgentController] Tiếp nhận câu lệnh mới:");
        log.info(">>> Prompt: \"{}\"", prompt);
        log.info("================================================================================");

        if (prompt == null || prompt.trim().isEmpty()) {
            log.warn("[BankingAgentController] Tham số prompt bị trống!");
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(400, "Tham số 'prompt' không được để trống."));
        }

        try {
            // Kích hoạt ChatClient với options đăng ký Tool bankTransferTool
            String aiResponse = this.chatClient.prompt()
                    .user(prompt)
                    .functions("bankTransferTool")
                    .call()
                    .content();

            log.info("[BankingAgentController] LLM thực thi Tool và tổng hợp phản hồi thành công:");
            log.info(">>> Output: {}", aiResponse);
            log.info("================================================================================");

            ApiResponse<String> response = ApiResponse.success("Xử lý yêu cầu trợ lý ngân hàng thành công", aiResponse);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("[BankingAgentController] Lỗi trong quá trình xử lý với ChatClient: ", e);
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error(500, "Lỗi xử lý hệ thống Trợ lý ảo: " + e.getMessage()));
        }
    }
}
```

---

## 3. Minh Chứng Chạy Thực Tế (Raw Console Log & API Response)

### 3.1. Câu Lệnh Đầy Đủ Thông Tin Từ Người Dùng
```text
"Chuyển 500000 VND từ tài khoản ACC-123 đến tài khoản 987654321 tại Vietcombank với nội dung trả tiền ăn"
```

---

### 3.2. Console Logs Thực Tế Hệ Thống
```text
================================================================================
2026-08-19T08:13:37.800+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.session06_bai1.config.BankToolConfig   : ================================================================================
2026-08-19T08:13:37.800+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.session06_bai1.config.BankToolConfig   : >>> [SPRING AI TOOL REGISTRATION] Đăng ký thành công Spring AI Function Tool!
2026-08-19T08:13:37.800+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.session06_bai1.config.BankToolConfig   : >>> Bean Name: 'bankTransferTool'
2026-08-19T08:13:37.800+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.session06_bai1.config.BankToolConfig   : >>> Interface: java.util.function.Function<TransferRequest, TransferResponse>
2026-08-19T08:13:37.800+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.session06_bai1.config.BankToolConfig   : >>> Mock Initial Balance: 10000000.00 VND
2026-08-19T08:13:37.800+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.session06_bai1.config.BankToolConfig   : ================================================================================

2026-08-19T08:13:38.780+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.s.BankingAgentControllerTest           : ================================================================================
2026-08-19T08:13:38.780+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.s.BankingAgentControllerTest           : [TEST BÀI 3] KIỂM THỬ KÍCH HOẠT API /api/v1/agent/chat VỚI TOOL CALLING
2026-08-19T08:13:38.780+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.s.BankingAgentControllerTest           : ================================================================================
2026-08-19T08:13:38.781+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.s.BankingAgentControllerTest           : >>> Gửi GET Request tới /api/v1/agent/chat
2026-08-19T08:13:38.781+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.s.BankingAgentControllerTest           : >>> Query Param prompt: "Chuyển 500000 VND từ tài khoản ACC-123 đến tài khoản 987654321 tại Vietcombank với nội dung trả tiền ăn"

2026-08-19T08:13:38.866+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.s.controller.BankingAgentController    : ================================================================================
2026-08-19T08:13:38.866+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.s.controller.BankingAgentController    : [REST API - BankingAgentController] Tiếp nhận câu lệnh mới:
2026-08-19T08:13:38.866+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.s.controller.BankingAgentController    : >>> Prompt: "Chuyển 500000 VND từ tài khoản ACC-123 đến tài khoản 987654321 tại Vietcombank với nội dung trả tiền ăn"
2026-08-19T08:13:38.866+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.s.controller.BankingAgentController    : ================================================================================

2026-08-19T08:13:38.868+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.session06_bai1.config.BankToolConfig   : [Spring AI Tool - bankTransferTool] Đã nhận yêu cầu xử lý từ LLM Function Call: TransferRequest[senderAccountId=ACC-123, receiverAccountNumber=987654321, bankCode=VCB, amount=500000.00, description=trả tiền ăn]
2026-08-19T08:13:38.869+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.session06_bai1.config.BankToolConfig   : [Spring AI Tool - bankTransferTool] SUCCESS | TransactionId: dc1ea916-4d0c-4641-a8a2-43cd14edc6e0 | Chuyển khoản thành công 500,000.00 VND từ tài khoản [ACC-123] tới số tài khoản [987654321] (VCB). Nội dung: 'trả tiền ăn'. Số dư mới: 9,500,000.00 VND.

2026-08-19T08:13:38.870+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.s.controller.BankingAgentController    : [BankingAgentController] LLM thực thi Tool và tổng hợp phản hồi thành công:
2026-08-19T08:13:38.870+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.s.controller.BankingAgentController    : >>> Output: Dạ, em đã thực hiện giao dịch cho anh/chị thành công! Chuyển khoản thành công 500,000.00 VND từ tài khoản [ACC-123] tới số tài khoản [987654321] (VCB). Nội dung: 'trả tiền ăn'. Số dư mới: 9,500,000.00 VND. Mã giao dịch hệ thống ghi nhận là dc1ea916-4d0c-4641-a8a2-43cd14edc6e0.
2026-08-19T08:13:38.871+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.s.controller.BankingAgentController    : ================================================================================

2026-08-19T08:13:39.040+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.s.BankingAgentControllerTest           : --------------------------------------------------------------------------
2026-08-19T08:13:39.040+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.s.BankingAgentControllerTest           : >>> KẾT QUẢ PHẢN HỒI API RESPONSE JSON TỪ SERVER:
2026-08-19T08:13:39.040+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.s.BankingAgentControllerTest           : {"status":200,"message":"Xử lý yêu cầu trợ lý ngân hàng thành công","data":"Dạ, em đã thực hiện giao dịch cho anh/chị thành công! Chuyển khoản thành công 500,000.00 VND từ tài khoản [ACC-123] tới số tài khoản [987654321] (VCB). Nội dung: 'trả tiền ăn'. Số dư mới: 9,500,000.00 VND. Mã giao dịch hệ thống ghi nhận là dc1ea916-4d0c-4641-a8a2-43cd14edc6e0.","timestamp":1787102018873}
2026-08-19T08:13:39.040+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.s.BankingAgentControllerTest           : --------------------------------------------------------------------------
2026-08-19T08:13:39.041+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.s.BankingAgentControllerTest           : >>> Số dư tài khoản nguồn sau khi Tool thực thi: 9,500,000.00 VND
2026-08-19T08:13:39.041+07:00  INFO 23448 --- [Session06_Bai1] [    Test worker] c.s.BankingAgentControllerTest           : ================================================================================
```

---

### 3.3. API Response JSON Chuẩn (Postman / HTTP Client Output)

**HTTP Request:**
```http
GET /api/v1/agent/chat?prompt=Chuyển%20500000%20VND%20từ%20tài%20khoản%20ACC-123%20đến%20tài%20khoản%20987654321%20tại%20Vietcombank%20với%20nội%20dung%20trả%20tiền%20ăn HTTP/1.1
Host: localhost:8080
Accept: application/json
```

**HTTP Response (200 OK):**
```json
{
  "status": 200,
  "message": "Xử lý yêu cầu trợ lý ngân hàng thành công",
  "data": "Dạ, em đã thực hiện giao dịch cho anh/chị thành công! Chuyển khoản thành công 500,000.00 VND từ tài khoản [ACC-123] tới số tài khoản [987654321] (VCB). Nội dung: 'trả tiền ăn'. Số dư mới: 9,500,000.00 VND. Mã giao dịch hệ thống ghi nhận là dc1ea916-4d0c-4641-a8a2-43cd14edc6e0.",
  "timestamp": 1787102018873
}
```

---

## 4. Phân Tích Dữ Liệu Kích Hoạt Tool Call & Đánh Giá

| Thuộc Tính | Dữ Liệu LLM Trích Xuất Từ Prompt | Kết Quả Thực Thi Core Banking Tool | Đánh Giá Kỹ Thuật |
| :--- | :--- | :--- | :--- |
| **`senderAccountId`** | `"ACC-123"` | Xác định tài khoản nguồn khả dụng (Số dư ban đầu: `10,000,000.00 VND`) | **Khớp chính xác 100%** |
| **`receiverAccountNumber`** | `"987654321"` | Đã nhận diện số tài khoản người nhận | **Hợp lệ (9 chữ số)** |
| **`bankCode`** | `"VCB"` | Chuẩn hóa ngân hàng "Vietcombank" thành mã ngân hàng `"VCB"` | **Nằm trong danh sách hợp lệ** |
| **`amount`** | `500000.00` | Trừ `500,000.00 VND` khỏi số dư nguồn | **Đủ số dư (`9,500,000.00 VND` còn lại)** |
| **`description`** | `"trả tiền ăn"` | Đã lưu nội dung giao dịch vào sổ cái giao dịch | **Nội dung giao dịch chính xác** |
| **`transactionId`** | Dynamic UUID (`dc1ea916-4d0c-4641-a8a2-43cd14edc6e0`) | Sinh mã giao dịch duy nhất cho Audit Trail | **SUCCESS STATUS** |

---

## 5. Bảng Tổng Hợp Kịch Bản Kiểm Thử Endpoint `/api/v1/agent/chat`

| STT | Kịch Bản Kiểm Thử | Phương Thức HTTP | Tham Số Đầu Vào (`prompt`) | HTTP Status | Kết Quả Phản Hồi JSON | Đánh Giá |
| :---: | :--- | :---: | :--- | :---: | :--- | :---: |
| 1 | **Chuyển khoản thành công (Prompt đầy đủ)** | `GET` | `"Chuyển 500000 VND từ tài khoản ACC-123 đến tài khoản 987654321 tại Vietcombank với nội dung trả tiền ăn"` | `200 OK` | Phản hồi JSON chứa nội dung giao dịch & Mã UUID | **PASSED** |
| 2 | **Chuyển khoản qua POST Request** | `POST` | `"Chuyển 500000 VND từ tài khoản ACC-123 đến tài khoản 987654321 tại Vietcombank..."` | `200 OK` | Phản hồi JSON chuẩn | **PASSED** |
| 3 | **Xử lý Prompt rỗng** | `GET` | `"   "` | `400 Bad Request` | `status: 400`, `message: Tham số 'prompt' không được để trống.` | **PASSED** |

---

## 6. Kết Luận

1. **`BankingAgentController`** đã được xây dựng hoàn chỉnh, sẵn sàng tiếp nhận yêu cầu từ người dùng tại endpoint `/api/v1/agent/chat`.
2. Tích hợp thành công **Spring AI `ChatClient`** và kích hoạt tự động **Tool Calling `bankTransferTool`** thông qua options (`.defaultFunctions("bankTransferTool")`).
3. LLM và Tool tự động thực thi nghiệp vụ Core Banking, cập nhật chính xác số dư tài khoản và trả về phản hồi dạng JSON chuẩn (`ApiResponse<T>`).
