package com.session06_bai1;

import com.session06_bai1.config.BankToolConfig;
import com.session06_bai1.dto.TransactionStatus;
import com.session06_bai1.dto.TransferRequest;
import com.session06_bai1.dto.TransferResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Description;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class BankToolConfigTest {

    private static final Logger log = LoggerFactory.getLogger(BankToolConfigTest.class);

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private BankToolConfig bankToolConfig;

    @Autowired
    @Qualifier("bankTransferTool")
    private Function<TransferRequest, TransferResponse> bankTransferTool;

    @BeforeEach
    void setUp() {
        bankToolConfig.resetBalance();
    }

    @Test
    @DisplayName("[TEST 1] Kiểm tra Bean bankTransferTool đã đăng ký thành công trong Spring Context và có Annotation @Description")
    void testSpringBeanRegistrationAndMetadata() throws NoSuchMethodException {
        log.info("================================================================ me");
        log.info("[TEST 1] KIỂM TRA ĐĂNG KÝ SPRING AI TOOL BEAN & METADATA DESCRIPTION");
        log.info("================================================================ me");

        // 1. Kiểm tra sự tồn tại của Bean trong Spring Context
        assertTrue(applicationContext.containsBean("bankTransferTool"), "Bean 'bankTransferTool' phải tồn tại trong Spring Context!");
        assertNotNull(bankTransferTool, "Function Bean 'bankTransferTool' phải được autowire thành công!");

        log.info(">>> Bean 'bankTransferTool' được tìm thấy thành công trong Spring Context.");
        log.info(">>> Kính thước Spring Application Context Beans: {}", applicationContext.getBeanDefinitionCount());

        // 2. Kiểm tra Annotation @Description metadata của Bean
        Method beanMethod = BankToolConfig.class.getMethod("bankTransferTool");
        assertTrue(beanMethod.isAnnotationPresent(Description.class), "Phương thức bankTransferTool() phải được đánh dấu bằng @Description!");

        Description descriptionAnno = beanMethod.getAnnotation(Description.class);
        String metadataDescription = descriptionAnno.value();

        assertNotNull(metadataDescription);
        assertFalse(metadataDescription.isBlank());

        log.info("--------------------------------------------------------------------------");
        log.info(">>> METADATA DESCRIPTION CỦA TOOL CHO LLM RECOGNITION:");
        log.info("{}", metadataDescription);
        log.info("--------------------------------------------------------------------------");
        log.info(">>> KẾT QUẢ: BEAN ĐÃ ĐƯỢC ĐĂNG KÝ THÀNH CÔNG DƯỚI DẠNG SPRING AI TOOL!");
    }

    @Test
    @DisplayName("[TEST 2] Giả lập Core Banking - Chuyển khoản THÀNH CÔNG khi đủ số dư")
    void testBankTransfer_Success_SufficientBalance() {
        log.info("================================================================ me");
        log.info("[TEST 2] GIẢ LẬP GIAO DỊCH CHUYỂN KHOẢN THÀNH CÔNG (ĐỦ SỐ DƯ)");
        log.info("================================================================ me");

        BigDecimal transferAmount = new BigDecimal("2000000.00"); // 2,000,000 VND < 10,000,000 VND
        TransferRequest request = new TransferRequest(
                "ACC-100293",
                "0123456789",
                "VCB",
                transferAmount,
                "Chuyen tien mua laptop"
        );

        log.info("Số dư khả dụng ban đầu: %,.2f VND", BankToolConfig.INITIAL_BALANCE);
        log.info("Yêu cầu chuyển khoản: Sender={}, Receiver={}, Bank={}, Amount=%,.2f VND",
                request.senderAccountId(), request.receiverAccountNumber(), request.bankCode(), request.amount());

        // Thực thi Tool
        TransferResponse response = bankTransferTool.apply(request);

        log.info("--------------------------------------------------------------------------");
        log.info(">>> KẾT QUẢ PHẢN HỒI TỪ TOOL CORE BANKING:");
        log.info("Transaction ID : {}", response.transactionId());
        log.info("Trạng thái     : {}", response.status());
        log.info("Thông báo      : {}", response.message());
        log.info("Số dư còn lại  : %,.2f VND", bankToolConfig.getCurrentBalance());
        log.info("--------------------------------------------------------------------------");

        // Assertions
        assertNotNull(response);
        assertNotNull(response.transactionId());
        assertEquals(TransactionStatus.SUCCESS, response.status());
        assertTrue(response.message().contains("Chuyển khoản thành công"));
        assertEquals(new BigDecimal("8000000.00"), bankToolConfig.getCurrentBalance());
    }

    @Test
    @DisplayName("[TEST 3] Giả lập Core Banking - Chuyển khoản THẤT BẠI khi thiếu số dư")
    void testBankTransfer_Failed_InsufficientBalance() {
        log.info("================================================================ me");
        log.info("[TEST 3] GIẢ LẬP GIAO DỊCH CHUYỂN KHOẢN THẤT BẠI (THIẾU SỐ DƯ)");
        log.info("================================================================ me");

        BigDecimal transferAmount = new BigDecimal("15000000.00"); // 15,000,000 VND > 10,000,000 VND
        TransferRequest request = new TransferRequest(
                "ACC-100293",
                "9876543210",
                "TCB",
                transferAmount,
                "Chuyen tien vuot qua so du"
        );

        log.info("Số dư khả dụng hiện tại: %,.2f VND", bankToolConfig.getCurrentBalance());
        log.info("Yêu cầu chuyển khoản: Sender={}, Receiver={}, Bank={}, Amount=%,.2f VND",
                request.senderAccountId(), request.receiverAccountNumber(), request.bankCode(), request.amount());

        // Thực thi Tool
        TransferResponse response = bankTransferTool.apply(request);

        log.info("--------------------------------------------------------------------------");
        log.info(">>> KẾT QUẢ PHẢN HỒI TỪ TOOL CORE BANKING:");
        log.info("Transaction ID : {}", response.transactionId());
        log.info("Trạng thái     : {}", response.status());
        log.info("Thông báo      : {}", response.message());
        log.info("Số dư còn lại  : %,.2f VND", bankToolConfig.getCurrentBalance());
        log.info("--------------------------------------------------------------------------");

        // Assertions
        assertNotNull(response);
        assertNotNull(response.transactionId());
        assertEquals(TransactionStatus.FAILED, response.status());
        assertTrue(response.message().contains("không đủ để thực hiện giao dịch"));
        // Số dư giữ nguyên
        assertEquals(BankToolConfig.INITIAL_BALANCE, bankToolConfig.getCurrentBalance());
    }
}
