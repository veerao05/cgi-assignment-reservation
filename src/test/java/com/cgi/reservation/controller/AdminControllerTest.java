package com.cgi.reservation.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cgi.reservation.events.BankTransferPaymentEvent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AdminController.class)
@TestPropertySource(properties = "bank-transfer.topic=bank-transfer-payment-update")
class AdminControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    @SuppressWarnings("rawtypes")
    private KafkaTemplate kafkaTemplate;

    @Test
    void publishPaymentEvent_returns202_andForwardsToConfiguredTopic() throws Exception {
        mockMvc.perform(post("/admin/publish-payment-event")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "paymentId": "PAY-1",
                                  "debtorAccountnumber": "ACC-1",
                                  "amountReceived": 100.00,
                                  "transactionDescription": "1401541457 P4145478"
                                }
                                """))
                .andExpect(status().isAccepted());

        // Verifies the @Value-injected topic name reaches the producer.
        verify(kafkaTemplate).send(eq("bank-transfer-payment-update"), any(BankTransferPaymentEvent.class));
    }
}
