package com.cgi.reservation.client.creditcard;

import com.cgi.reservation.client.creditcard.dto.CCPaymentStatusResponse;
import com.cgi.reservation.client.creditcard.dto.CCPaymentStatusRetrievalRequest;
import com.cgi.reservation.client.creditcard.dto.CreditCardPaymentStatus;
import com.cgi.reservation.exception.CreditCardPaymentServiceException;
import com.cgi.reservation.exception.InvalidPaymentReferenceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Thin client over the external credit-card-payment-service.
 *
 * Exception mapping by upstream response (so the client sees the right HTTP status,
 * not a blanket 502 for everything):
 * <ul>
 *   <li>200 + status REJECTED   — handled by ReservationStatusResolver as a business rejection (422)</li>
 *   <li>404 Payment not found   — {@link InvalidPaymentReferenceException} → 400 (caller-supplied bad reference)</li>
 *   <li>4xx other than 404      — {@link CreditCardPaymentServiceException} → 502, logged at ERROR
 *                                 (our request is malformed/unauthorized — this is a bug to alert on)</li>
 *   <li>5xx / timeout / I/O     — {@link CreditCardPaymentServiceException} → 502 (upstream unreachable)</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CreditCardPaymentClient {

    private final RestClient creditCardPaymentRestClient;

    public CreditCardPaymentStatus getPaymentStatus(String paymentReference) {
        log.info("Calling credit-card-payment-service for paymentReference={}", paymentReference);

        try {
            CCPaymentStatusResponse response = creditCardPaymentRestClient.post()
                    .uri("/payment-status")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(CCPaymentStatusRetrievalRequest.builder()
                            .paymentReference(paymentReference)
                            .build())
                    .retrieve()
                    .body(CCPaymentStatusResponse.class);

            if (response == null || response.status() == null) {
                throw new CreditCardPaymentServiceException(
                        "credit-card-payment-service returned an empty/invalid response");
            }

            log.debug("credit-card-payment-service response: {}", response);
            return response.status();

        } catch (HttpClientErrorException.NotFound ex) {
            // 404 — upstream has no record of this paymentReference. Caller supplied a bad one.
            log.warn("credit-card-payment-service: paymentReference '{}' not found", paymentReference);
            throw new InvalidPaymentReferenceException(
                    "Unknown credit-card paymentReference: " + paymentReference);
        } catch (HttpClientErrorException ex) {
            // 4xx other than 404 — our request is malformed/unauthorized. Surface as 502 so the
            // client retries, and log loud enough to page someone — this needs a code fix.
            log.error("credit-card-payment-service rejected our request: status={}, body={}",
                    ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new CreditCardPaymentServiceException(
                    "credit-card-payment-service rejected the request: " + ex.getStatusCode(), ex);
        } catch (RestClientException ex) {
            // 5xx, ResourceAccessException (connect/read timeout), body-decode failures.
            log.error("credit-card-payment-service unavailable for paymentReference={}: {}",
                    paymentReference, ex.getMessage());
            throw new CreditCardPaymentServiceException(
                    "credit-card-payment-service is unavailable: " + ex.getMessage(), ex);
        }
    }
}
