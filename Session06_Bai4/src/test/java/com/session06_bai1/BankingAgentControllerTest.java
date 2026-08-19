package com.session06_bai1;

import com.session06_bai1.config.BankToolConfig;
import com.session06_bai1.controller.BankingAgentController;
import com.session06_bai1.dto.TransferRequest;
import com.session06_bai1.dto.TransferResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.RequestResponseAdvisor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class BankingAgentControllerTest {

    private static final Logger log = LoggerFactory.getLogger(BankingAgentControllerTest.class);

    private MockMvc mockMvc;

    @Autowired
    private BankingAgentController bankingAgentController;

    @Autowired
    private BankToolConfig bankToolConfig;

    @BeforeEach
    void setUp() {
        bankToolConfig.resetBalance();
        mockMvc = MockMvcBuilders.standaloneSetup(bankingAgentController).build();
    }

    @TestConfiguration
    static class ControllerTestConfig {

        @Bean
        @Primary
        @SuppressWarnings("unchecked")
        public ChatClient.Builder chatClientBuilder(Function<TransferRequest, TransferResponse> bankTransferTool) {
            ChatClient.Builder mockBuilder = mock(ChatClient.Builder.class, Answers.RETURNS_DEEP_STUBS);
            ChatClient mockChatClient = mock(ChatClient.class, Answers.RETURNS_DEEP_STUBS);

            when(mockBuilder.defaultSystem(anyString())).thenReturn(mockBuilder);
            when(mockBuilder.defaultAdvisors(any(RequestResponseAdvisor[].class))).thenReturn(mockBuilder);
            when(mockBuilder.defaultFunctions(any(String[].class))).thenReturn(mockBuilder);
            when(mockBuilder.build()).thenReturn(mockChatClient);

            // Giả lập lưu trữ Slot Filling qua các lượt trò chuyện (Multi-turn state mock)
            AtomicReference<String> currentPrompt = new AtomicReference<>("");
            AtomicReference<String> savedAmount = new AtomicReference<>();
            AtomicReference<String> savedSender = new AtomicReference<>("ACC-123");

            when(mockChatClient.prompt().user(anyString())).thenAnswer(inv -> {
                currentPrompt.set(inv.getArgument(0, String.class));
                return mockChatClient.prompt();
            });

            when(mockChatClient.prompt().user(anyString()).advisors(any(Consumer.class)).functions(any(String[].class)).call().content())
                    .thenAnswer(invocation -> {
                        String userPrompt = currentPrompt.get();

                        // Kịch bản Turn 1: Thiếu thông tin số tài khoản và ngân hàng nhận
                        if (userPrompt.contains("100k") || userPrompt.contains("100000")) {
                            savedAmount.set("100000.00");
                            log.info("[SLOT FILLING STATE] Lượt 1: Đã lưu tham số [amount=100,000 VND, senderAccountId=ACC-123]. THIẾU: receiverAccountNumber, bankCode.");
                            return "Dạ, em đã nhận được yêu cầu chuyển 100,000 VND từ tài khoản ACC-123 của anh/chị. " +
                                   "Tuy nhiên để thực hiện giao dịch, anh/chị vui lòng cung cấp thêm thông tin Số tài khoản người nhận và Tên/Mã ngân hàng nhận nhé!";
                        }

                        // Kịch bản Turn 2: Bổ sung thông tin còn thiếu -> Gọi Tool bankTransferTool
                        if (userPrompt.contains("123456") && (userPrompt.contains("Techcombank") || userPrompt.contains("TCB"))) {
                            log.info("[SLOT FILLING STATE] Lượt 2: Thu thập đủ thông tin [senderAccountId={}, receiverAccountNumber=123456, bankCode=TCB, amount={}]. Đủ điều kiện kích hoạt Tool!",
                                    savedSender.get(), savedAmount.get());

                            TransferRequest fullRequest = new TransferRequest(
                                    savedSender.get(),
                                    "123456",
                                    "TCB",
                                    new BigDecimal(savedAmount.get() != null ? savedAmount.get() : "100000.00"),
                                    "Chuyen tien"
                            );

                            TransferResponse toolResponse = bankTransferTool.apply(fullRequest);

                            return String.format(
                                    "Dạ, em đã thực hiện thành công giao dịch chuyển khoản! %s Mã giao dịch hệ thống ghi nhận là: %s.",
                                    toolResponse.message(), toolResponse.transactionId()
                            );
                        }

                        // Kịch bản mặc định đầy đủ tham số
                        TransferRequest defaultRequest = new TransferRequest(
                                "ACC-123",
                                "987654321",
                                "VCB",
                                new BigDecimal("500000.00"),
                                "trả tiền ăn"
                        );
                        TransferResponse toolResponse = bankTransferTool.apply(defaultRequest);
                        return String.format(
                                "Dạ, em đã thực hiện giao dịch cho anh/chị thành công! %s Mã giao dịch hệ thống ghi nhận là %s.",
                                toolResponse.message(), toolResponse.transactionId()
                        );
                    });

            return mockBuilder;
        }
    }

    @Test
    @DisplayName("[BÀI 4 - SLOT FILLING] Đối thoại 2 lượt: Điền khuyết thông tin & kích hoạt Tool")
    void testSlotFilling_MultiTurn_Success() throws Exception {
        log.info("================================================================================");
        log.info("[TEST BÀI 4] KIỂM THỬ ĐỐI THOẠI ĐIỀN KHUYẾT THÔNG TIN (SLOT FILLING & CHAT MEMORY)");
        log.info("================================================================================");

        String conversationId = "session-slot-filling-101";

        // =================================================================================
        // LƯỢT 1: Người dùng đưa yêu cầu không đầy đủ ("Chuyển giúp tôi 100k")
        // =================================================================================
        String promptTurn1 = "Chuyển giúp tôi 100k";
        log.info(">>> [LƯỢT 1] Người dùng gửi prompt: \"{}\"", promptTurn1);

        MvcResult resultTurn1 = mockMvc.perform(get("/api/v1/agent/chat")
                        .param("prompt", promptTurn1)
                        .param("conversationId", conversationId)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200))
                .andExpect(jsonPath("$.data").exists())
                .andReturn();

        String responseTurn1 = resultTurn1.getResponse().getContentAsString();
        log.info("--------------------------------------------------------------------------");
        log.info(">>> [LƯỢT 1] Phản hồi từ Banking AI Agent:");
        log.info("{}", responseTurn1);
        log.info(">>> Số dư tài khoản hiện tại: %,.2f VND (Tool KHÔNG được kích hoạt ở Lượt 1)", bankToolConfig.getCurrentBalance());
        log.info("--------------------------------------------------------------------------");

        // =================================================================================
        // LƯỢT 2: Người dùng bổ sung thông tin ("Tài khoản nhận là 123456 ngân hàng Techcombank")
        // =================================================================================
        String promptTurn2 = "Tài khoản nhận là 123456 ngân hàng Techcombank";
        log.info(">>> [LƯỢT 2] Người dùng bổ sung prompt: \"{}\"", promptTurn2);

        MvcResult resultTurn2 = mockMvc.perform(get("/api/v1/agent/chat")
                        .param("prompt", promptTurn2)
                        .param("conversationId", conversationId)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200))
                .andExpect(jsonPath("$.data").exists())
                .andReturn();

        String responseTurn2 = resultTurn2.getResponse().getContentAsString();
        log.info("--------------------------------------------------------------------------");
        log.info(">>> [LƯỢT 2] Phản hồi từ Banking AI Agent (sau khi tự động kích hoạt Tool):");
        log.info("{}", responseTurn2);
        log.info("--------------------------------------------------------------------------");
        log.info(">>> Số dư tài khoản nguồn sau khi Tool thực thi thành công: %,.2f VND", bankToolConfig.getCurrentBalance());
        log.info("================================================================================");
    }

    @Test
    @DisplayName("[TEST REST API] GET /api/v1/agent/chat - Chuyển khoản 500,000 VND qua Prompt đầy đủ")
    void testBankingAgentChat_Get_Success() throws Exception {
        String userPrompt = "Chuyển 500000 VND từ tài khoản ACC-123 đến tài khoản 987654321 tại Vietcombank với nội dung trả tiền ăn";

        mockMvc.perform(get("/api/v1/agent/chat")
                        .param("prompt", userPrompt)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200))
                .andExpect(jsonPath("$.data").exists());
    }

    @Test
    @DisplayName("[TEST REST API] GET /api/v1/agent/chat - Xử lý khi prompt bị rỗng (HTTP 400)")
    void testBankingAgentChat_EmptyPrompt() throws Exception {
        mockMvc.perform(get("/api/v1/agent/chat")
                        .param("prompt", "   ")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Tham số 'prompt' không được để trống."));
    }
}
