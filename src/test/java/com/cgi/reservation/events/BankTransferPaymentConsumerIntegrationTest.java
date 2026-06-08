package com.cgi.reservation.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import com.cgi.reservation.facade.ReservationFacade;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * End-to-end Kafka pipeline test: publish to the real topic on an embedded broker, let the
 * production @KafkaListener consume, and verify the configured @Valid + DefaultErrorHandler
 * actually route malformed payloads to the DLT instead of crashing the consumer or
 * silently dropping a payment.
 *
 * Validates fix #3 end-to-end (validation annotations + KafkaConfig.kafkaErrorHandler
 * working together), which mocked unit tests cannot cover.
 *
 * Scheduler cron is moved to Jan 1 00:00 so the auto-cancel job can't fire during the run.
 */
@SpringBootTest
@EmbeddedKafka(
        partitions = 1,
        topics = {"bank-transfer-payment-update", "bank-transfer-payment-update.DLT"})
@TestPropertySource(properties = "reservation.auto-cancel.cron=0 0 0 1 1 *")
class BankTransferPaymentConsumerIntegrationTest {

    private static final String TOPIC = "bank-transfer-payment-update";
    private static final String DLT_TOPIC = "bank-transfer-payment-update.DLT";

    @Autowired
    private KafkaTemplate<Object, Object> kafkaTemplate;

    // @EmbeddedKafka registers this bean at runtime via a ContextCustomizer, which IntelliJ's
    // static Spring model doesn't see — hence the spurious "No beans of type found" warning.
    @Autowired
    @SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
    private EmbeddedKafkaBroker embeddedKafkaBroker;

    @MockitoBean
    private ReservationFacade reservationFacade;

    private Consumer<String, byte[]> dltConsumer;

    @BeforeEach
    void subscribeToDlt() {
        Map<String, Object> props = KafkaTestUtils.consumerProps(
                embeddedKafkaBroker, "test-dlt-group", true);
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class);
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        dltConsumer = new DefaultKafkaConsumerFactory<String, byte[]>(props).createConsumer();
        dltConsumer.subscribe(List.of(DLT_TOPIC));
    }

    @AfterEach
    void closeDltConsumer() {
        dltConsumer.close();
    }

    @Test
    void validEvent_isDeserializedAndPassedToFacade() {
        BankTransferPaymentEvent event = new BankTransferPaymentEvent(
                "PAY-1", "ACC-1", new BigDecimal("100"), "1401541457 P4145478");

        kafkaTemplate.send(TOPIC, event);

        verify(reservationFacade, timeout(10_000)).applyBankTransferPayment(eq(4145478L), any());
    }

    /**
     * Fix #3's failure mode: a malformed event would NPE inside the facade, get retried 10×
     * by the default Spring Kafka handler, then be silently dropped while wedging the
     * partition. After fix #3, validation rejects it before any DB work happens and the
     * configured DefaultErrorHandler ships it straight to the DLT (no retry, no facade call).
     */
    @Test
    void eventMissingAmountReceived_isRoutedToDlt_facadeNeverInvoked() {
        BankTransferPaymentEvent invalid = new BankTransferPaymentEvent(
                "PAY-2", "ACC-1", null, "1401541457 P4145479");

        kafkaTemplate.send(TOPIC, invalid);

        ConsumerRecord<String, byte[]> dltRecord = KafkaTestUtils.getSingleRecord(
                dltConsumer, DLT_TOPIC, Duration.ofSeconds(10));

        // The DLT carries the original payload bytes plus failure metadata in headers.
        assertThat(new String(dltRecord.value())).contains("PAY-2");
        verify(reservationFacade, never()).applyBankTransferPayment(any(), any());
    }

    @Test
    void eventWithBlankPaymentId_isRoutedToDlt_facadeNeverInvoked() {
        BankTransferPaymentEvent invalid = new BankTransferPaymentEvent(
                "", "ACC-1", new BigDecimal("100"), "1401541457 P4145480");

        kafkaTemplate.send(TOPIC, invalid);

        ConsumerRecord<String, byte[]> dltRecord = KafkaTestUtils.getSingleRecord(
                dltConsumer, DLT_TOPIC, Duration.ofSeconds(10));

        assertThat(new String(dltRecord.value())).contains("P4145480");
        verify(reservationFacade, never()).applyBankTransferPayment(any(), any());
    }
}
