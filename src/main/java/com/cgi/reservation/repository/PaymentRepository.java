package com.cgi.reservation.repository;

import com.cgi.reservation.models.Payment;
import com.cgi.reservation.models.enums.PaymentMode;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    boolean existsByPaymentReferenceAndPaymentMode(String paymentReference, PaymentMode paymentMode);
}
