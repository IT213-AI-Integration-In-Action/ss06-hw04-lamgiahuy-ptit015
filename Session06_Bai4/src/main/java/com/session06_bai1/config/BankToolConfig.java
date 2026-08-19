package com.session06_bai1.config;

import com.session06_bai1.dto.TransferRequest;
import com.session06_bai1.dto.TransferResponse;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.InMemoryChatMemory;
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
     * Đăng ký Bean ChatMemory (InMemoryChatMemory) lưu trữ lịch sử đối thoại giữa người dùng và Agent,
     * phục vụ cho kỹ thuật Slot Filling (điền khuyết thông tin) qua các lượt hội thoại.
     *
     * @return ChatMemory lưu trong bộ nhớ RAM
     */
    @Bean
    public ChatMemory chatMemory() {
        return new InMemoryChatMemory();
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

    /**
     * Lấy số dư tài khoản hiện tại (phục vụ kiểm thử).
     */
    public BigDecimal getCurrentBalance() {
        return currentBalance.get();
    }

    /**
     * Khôi phục số dư ban đầu cho các test cases.
     */
    public void resetBalance() {
        currentBalance.set(INITIAL_BALANCE);
    }
}
