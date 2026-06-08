package com.cgi.reservation.controller;

import com.cgi.reservation.events.BankTransferPaymentEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Testing/demo only — lets you publish a bank-transfer payment event via REST instead of
 * needing a Kafka CLI. The real producer is the bank's system, not this endpoint.
 * Remove or guard behind a profile before any production-like deployment.
 */
@Slf4j
@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminController {

    private final KafkaTemplate<Object, Object> kafkaTemplate;   // matches Spring Boot's auto-configured bean shape

    @Value("${bank-transfer.topic}")
    private String topic;

    @PostMapping("/publish-payment-event")
    public ResponseEntity<Void> publishPaymentEvent(@RequestBody BankTransferPaymentEvent event) {
        log.info("Publishing test event to {}: paymentId={}", topic, event.paymentId());
        kafkaTemplate.send(topic, event);
        return ResponseEntity.accepted().build();
    }
}
