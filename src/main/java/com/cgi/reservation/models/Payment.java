package com.cgi.reservation.models;

import com.cgi.reservation.models.enums.PaymentMode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Unified audit row for any payment movement against a reservation:
 * - CASH         : one row per booking, full price up-front, paymentReference = null
 * - CREDIT_CARD  : one row per booking, full price, paymentReference = upstream payment ref
 * - BANK_TRANSFER: one row per Kafka event, partial amounts, paymentReference = event paymentId
 */
@Entity
@Table(name = "payment")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Payment {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @Column(name = "reservation_id", nullable = false)
    private Long reservationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_mode", nullable = false, length = 20)
    private PaymentMode paymentMode;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    /**
     * External identifier: CC upstream ref, or bank-transfer event paymentId. Null for CASH.
     */
    @Column(name = "payment_reference")
    private String paymentReference;

    /**
     * Bank-transfer only — set by the Kafka consumer from the event payload.
     */
    @Column(name = "debtor_account_number")
    private String debtorAccountNumber;

    /**
     * Bank-transfer only — original event description ("<E2E id> <reservationId>").
     */
    @Column(name = "transaction_description")
    private String transactionDescription;

    @Setter(AccessLevel.NONE)
    @Column(name = "received_at", nullable = false, updatable = false)
    private Instant receivedAt;

    @PrePersist
    void onCreate() {
        this.receivedAt = Instant.now();
    }
}
