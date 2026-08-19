package com.session06_bai1.controller;

import com.session06_bai1.dto.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.AbstractChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Spring REST Controller tiếp nhận yêu cầu từ người dùng, tương tác với Spring AI ChatClient,
 * quản lý ngữ cảnh đối thoại (Chat Memory) để xử lý điền khuyết thông tin (Slot Filling),
 * và chỉ tự động kích hoạt Tool Calling ('bankTransferTool') khi thu thập đủ tất cả thông tin bắt buộc.
 */
@RestController
@RequestMapping("/api/v1/agent")
public class BankingAgentController {

    private static final Logger log = LoggerFactory.getLogger(BankingAgentController.class);

    public static final String SYSTEM_PROMPT = """
            Bạn là Trợ lý ảo Giao dịch viên Ngân hàng RikkeiPay Assistant, chuyên nghiệp, cẩn trọng và lịch sự.
            Nhiệm vụ của bạn là hỗ trợ người dùng thực hiện các giao dịch chuyển tiền an toàn.

            QUY TẮC QUAN TRỌNG VỀ THAM SỐ VÀ SLOT FILLING (ĐIỀN KHUYẾT THÔNG TIN):
            1. Các tham số BẮT BUỘC để thực hiện giao dịch chuyển khoản gồm:
               - senderAccountId: ID tài khoản nguồn (Nếu người dùng không nêu rõ, mặc định sử dụng tài khoản hiện tại của họ là 'ACC-123').
               - receiverAccountNumber: Số tài khoản người nhận (dãy số từ 6 đến 20 chữ số).
               - bankCode: Mã ngân hàng nhận hợp lệ (VCB, TCB, MB, ACB, BIDV, CTG, VPB, TPB, STB, VIB).
               - amount: Số tiền chuyển khoản (phải > 10000 VND).
               - description: Nội dung chuyển tiền (nếu không có có thể tự động điền 'Chuyen tien').

            2. QUY TRÌNH XỬ LÝ THIẾU THÔNG TIN (SLOT FILLING):
               - Khi người dùng gửi yêu cầu, bạn phải phân tích kỹ câu lệnh hiện tại VÀ lịch sử trò chuyện trong Chat Memory để xác định xem đã thu thập ĐỦ 4 tham số bắt buộc hay chưa.
               - NẾU THIẾU BẤT KỲ THAM SỐ NÀO (ví dụ: mới có số tiền mà chưa có số tài khoản nhận hoặc ngân hàng nhận):
                 + BẠN TUYỆT ĐỐI KHÔNG ĐƯỢC KÍCH HOẠT VÀ KHÔNG ĐƯỢC GỌI TOOL 'bankTransferTool'.
                 + Phản hồi lại người dùng một cách lịch sự, xác nhận các thông tin đã nhận và hỏi xin bổ sung các thông tin còn thiếu.

            3. QUY TRÌNH KÍCH HOẠT TOOL 'bankTransferTool':
               - CHỈ KHI NÀO đã thu thập ĐẦY ĐỦ cả 4 tham số bắt buộc (senderAccountId, receiverAccountNumber, bankCode, amount), bạn mới được phép gọi công cụ 'bankTransferTool'.
               - Sau khi công cụ thực thi xong, hãy tổng hợp kết quả phản hồi cho người dùng rõ ràng, bao gồm số tiền, tài khoản nhận, ngân hàng nhận, số dư mới và mã giao dịch.
            """;

    private final ChatClient chatClient;
    private final ChatMemory chatMemory;

    /**
     * Tích hợp ChatClient qua Dependency Injection, đăng ký ChatMemory Advisor và Tool 'bankTransferTool'.
     *
     * @param chatClientBuilder Builder từ Spring AI Autoconfiguration
     * @param chatMemory Bean bộ nhớ hội thoại InMemoryChatMemory
     */
    public BankingAgentController(ChatClient.Builder chatClientBuilder, ChatMemory chatMemory) {
        this.chatMemory = chatMemory;
        this.chatClient = chatClientBuilder
                .defaultSystem(SYSTEM_PROMPT)
                .defaultAdvisors(new MessageChatMemoryAdvisor(chatMemory))
                .defaultFunctions("bankTransferTool")
                .build();
    }

    /**
     * Endpoint HTTP GET /api/v1/agent/chat nhận câu lệnh của người dùng qua query parameter 'prompt'.
     *
     * @param prompt Tin nhắn/câu lệnh tự nhiên của người dùng
     * @param conversationId Mã định danh phiên đối thoại (mặc định 'session-001')
     * @return Response API JSON chuẩn
     */
    @GetMapping("/chat")
    public ResponseEntity<ApiResponse<String>> chatGet(
            @RequestParam("prompt") String prompt,
            @RequestParam(value = "conversationId", defaultValue = "session-001") String conversationId) {
        return processChatRequest(prompt, conversationId);
    }

    /**
     * Endpoint HTTP POST /api/v1/agent/chat nhận câu lệnh của người dùng qua request parameter 'prompt'.
     *
     * @param prompt Tin nhắn/câu lệnh tự nhiên của người dùng
     * @param conversationId Mã định danh phiên đối thoại (mặc định 'session-001')
     * @return Response API JSON chuẩn
     */
    @PostMapping("/chat")
    public ResponseEntity<ApiResponse<String>> chatPost(
            @RequestParam("prompt") String prompt,
            @RequestParam(value = "conversationId", defaultValue = "session-001") String conversationId) {
        return processChatRequest(prompt, conversationId);
    }

    /**
     * Xử lý luồng giao tiếp với ChatClient (Slot Filling & Chat Memory), tự động gọi Tool khi đủ thông tin.
     *
     * @param prompt Yêu cầu từ người dùng
     * @param conversationId ID phiên trò chuyện
     * @return ResponseEntity chứa ApiResponse<String>
     */
    private ResponseEntity<ApiResponse<String>> processChatRequest(String prompt, String conversationId) {
        log.info("================================================================================");
        log.info("[REST API - BankingAgentController] Tiếp nhận câu lệnh mới:");
        log.info(">>> Conversation ID: {}", conversationId);
        log.info(">>> Prompt: \"{}\"", prompt);
        log.info("================================================================================");

        if (prompt == null || prompt.trim().isEmpty()) {
            log.warn("[BankingAgentController] Tham số prompt bị trống!");
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(400, "Tham số 'prompt' không được để trống."));
        }

        try {
            // Kích hoạt ChatClient tích hợp ChatMemoryAdvisor và Tool bankTransferTool
            String aiResponse = this.chatClient.prompt()
                    .user(prompt)
            .advisors(a -> a.param(AbstractChatMemoryAdvisor.CHAT_MEMORY_CONVERSATION_ID_KEY, conversationId))
                    .functions("bankTransferTool")
                    .call()
                    .content();

            log.info("[BankingAgentController] Phản hồi từ Agent (ConversationID: {}):", conversationId);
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

    /**
     * Lấy Bean ChatMemory (phục vụ kiểm thử / reset bộ nhớ).
     */
    public ChatMemory getChatMemory() {
        return chatMemory;
    }
}
