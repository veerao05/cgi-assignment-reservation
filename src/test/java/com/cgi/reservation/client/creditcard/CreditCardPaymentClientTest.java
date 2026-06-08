package com.cgi.reservation.client.creditcard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.cgi.reservation.client.creditcard.dto.CreditCardPaymentStatus;
import com.cgi.reservation.exception.CreditCardPaymentServiceException;
import com.cgi.reservation.exception.InvalidPaymentReferenceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * Locks down fix #6 — the upstream HTTP status → exception mapping. Uses
 * MockRestServiceServer bound to the RestClient builder so requests never
 * leave the JVM. Network-failure paths (ResourceAccessException from a real
 * connect/read timeout) aren't reachable with the mock server — they fall
 * through the same {@code RestClientException} branch in production and would
 * need an integration test with a real socket to exercise end-to-end.
 */
class CreditCardPaymentClientTest {

    private static final String BASE_URL = "http://stub.local";
    private MockRestServiceServer server;
    private CreditCardPaymentClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        server = MockRestServiceServer.bindTo(builder).build();
        client = new CreditCardPaymentClient(builder.build());
    }

    @Test
    void status200_confirmed_returnsConfirmed() {
        server.expect(requestTo(BASE_URL + "/payment-status"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("""
                        {"lastUpdateDate":"2026-01-01T00:00:00Z","status":"CONFIRMED"}
                        """, MediaType.APPLICATION_JSON));

        assertThat(client.getPaymentStatus("REF-1")).isEqualTo(CreditCardPaymentStatus.CONFIRMED);
        server.verify();
    }

    @Test
    void status200_rejected_returnsRejected() {
        server.expect(requestTo(BASE_URL + "/payment-status"))
                .andRespond(withSuccess("""
                        {"lastUpdateDate":"2026-01-01T00:00:00Z","status":"REJECTED"}
                        """, MediaType.APPLICATION_JSON));

        assertThat(client.getPaymentStatus("REF-1")).isEqualTo(CreditCardPaymentStatus.REJECTED);
    }

    /**
     * The crux of fix #6: a 404 from upstream means the caller supplied a paymentReference
     * the upstream doesn't know about — it's a 400-style caller error, not a 502 outage.
     */
    @Test
    void status404_throwsInvalidPaymentReferenceException() {
        server.expect(requestTo(BASE_URL + "/payment-status"))
                .andRespond(withResourceNotFound());

        assertThatThrownBy(() -> client.getPaymentStatus("UNKNOWN-REF"))
                .isInstanceOf(InvalidPaymentReferenceException.class)
                .hasMessageContaining("UNKNOWN-REF");
    }

    @Test
    void status400_throwsCreditCardPaymentServiceException() {
        // 4xx other than 404 — our request is malformed/unauthorized. Surface as service error.
        server.expect(requestTo(BASE_URL + "/payment-status"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST).body("malformed request"));

        assertThatThrownBy(() -> client.getPaymentStatus("REF-1"))
                .isInstanceOf(CreditCardPaymentServiceException.class)
                .hasMessageContaining("400");
    }

    @Test
    void status401_throwsCreditCardPaymentServiceException() {
        server.expect(requestTo(BASE_URL + "/payment-status"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> client.getPaymentStatus("REF-1"))
                .isInstanceOf(CreditCardPaymentServiceException.class);
    }

    @Test
    void status500_throwsCreditCardPaymentServiceException() {
        server.expect(requestTo(BASE_URL + "/payment-status"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> client.getPaymentStatus("REF-1"))
                .isInstanceOf(CreditCardPaymentServiceException.class)
                .hasMessageContaining("unavailable");
    }

    @Test
    void responseBodyWithNullStatus_throwsCreditCardPaymentServiceException() {
        server.expect(requestTo(BASE_URL + "/payment-status"))
                .andRespond(withSuccess("""
                        {"lastUpdateDate":"2026-01-01T00:00:00Z"}
                        """, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.getPaymentStatus("REF-1"))
                .isInstanceOf(CreditCardPaymentServiceException.class)
                .hasMessageContaining("empty/invalid response");
    }
}
