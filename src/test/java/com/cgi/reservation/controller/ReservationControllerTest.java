package com.cgi.reservation.controller;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cgi.reservation.dto.ReservationResponse;
import com.cgi.reservation.exception.CreditCardPaymentRejectedException;
import com.cgi.reservation.exception.CreditCardPaymentServiceException;
import com.cgi.reservation.exception.InvalidPaymentReferenceException;
import com.cgi.reservation.exception.InvalidReservationException;
import com.cgi.reservation.facade.ReservationFacade;
import com.cgi.reservation.models.enums.ReservationStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ReservationController.class)
class ReservationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ReservationFacade reservationFacade;

    // ── happy paths ──────────────────────────────────────────────────────────

    @Test
    void cashReservation_returns201WithResponseBody() throws Exception {
        when(reservationFacade.createReservation(any()))
                .thenReturn(new ReservationResponse("P4145478", ReservationStatus.CONFIRMED));

        mockMvc.perform(post("/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerName": "Alice",
                                  "roomNumber": 101,
                                  "startDate": "2099-06-01",
                                  "endDate": "2099-06-03",
                                  "roomSegment": "SMALL",
                                  "paymentMode": "CASH"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.reservationId").value("P4145478"))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void creditCardReservation_returns201WithResponseBody() throws Exception {
        when(reservationFacade.createReservation(any()))
                .thenReturn(new ReservationResponse("P4145479", ReservationStatus.CONFIRMED));

        mockMvc.perform(post("/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerName": "Bob",
                                  "roomNumber": 202,
                                  "startDate": "2099-07-01",
                                  "endDate": "2099-07-05",
                                  "roomSegment": "LARGE",
                                  "paymentMode": "CREDIT_CARD",
                                  "paymentReference": "CC-REF-1"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reservationId").value("P4145479"));
    }

    // ── bean-validation failures (handled by @Valid + GlobalExceptionHandler) ─

    @Test
    void blankCustomerName_returns400_validationFailed() throws Exception {
        mockMvc.perform(post("/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerName": "",
                                  "roomNumber": 101,
                                  "startDate": "2099-06-01",
                                  "endDate": "2099-06-03",
                                  "roomSegment": "SMALL",
                                  "paymentMode": "CASH"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.instance").value("/reservations"))
                .andExpect(jsonPath("$.errors[?(@.field == 'customerName')]").exists());
    }

    @Test
    void nonPositiveRoomNumber_returns400_validationFailed() throws Exception {
        mockMvc.perform(post("/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerName": "Alice",
                                  "roomNumber": 0,
                                  "startDate": "2099-06-01",
                                  "endDate": "2099-06-03",
                                  "roomSegment": "SMALL",
                                  "paymentMode": "CASH"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[?(@.field == 'roomNumber')]").exists());
    }

    @Test
    void pastStartDate_returns400_validationFailed() throws Exception {
        mockMvc.perform(post("/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerName": "Alice",
                                  "roomNumber": 101,
                                  "startDate": "1900-01-01",
                                  "endDate": "1900-01-05",
                                  "roomSegment": "SMALL",
                                  "paymentMode": "CASH"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[?(@.field == 'startDate')]").exists());
    }

    @Test
    void missingPaymentMode_returns400_validationFailed() throws Exception {
        mockMvc.perform(post("/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerName": "Alice",
                                  "roomNumber": 101,
                                  "startDate": "2099-06-01",
                                  "endDate": "2099-06-03",
                                  "roomSegment": "SMALL"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[?(@.field == 'paymentMode')]").exists());
    }

    @Test
    void multipleValidationErrors_allReportedInErrorsArray() throws Exception {
        mockMvc.perform(post("/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerName": "",
                                  "roomNumber": -1,
                                  "startDate": "2099-06-01",
                                  "endDate": "2099-06-03",
                                  "roomSegment": "SMALL",
                                  "paymentMode": "CASH"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasSize(2)));
    }

    // ── parse failures (HttpMessageNotReadableException) ─────────────────────

    @Test
    void malformedJson_returns400_malformedRequest() throws Exception {
        mockMvc.perform(post("/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ not valid json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void unknownPaymentModeEnum_returns400_malformedRequest() throws Exception {
        mockMvc.perform(post("/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerName": "Alice",
                                  "roomNumber": 101,
                                  "startDate": "2099-06-01",
                                  "endDate": "2099-06-03",
                                  "roomSegment": "SMALL",
                                  "paymentMode": "BITCOIN"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    // ── protocol errors (handled by GlobalExceptionHandler, not the catch-all 500) ──

    @Test
    void wrongHttpMethod_returns405_methodNotAllowed() throws Exception {
        mockMvc.perform(get("/reservations"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void unsupportedMediaType_returns415_unsupportedMediaType() throws Exception {
        mockMvc.perform(post("/reservations")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(validCashPayload()))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    // ── facade-thrown exceptions handled by GlobalExceptionHandler ───────────

    @Test
    void facadeThrowsInvalidReservation_returns400_invalidReservation() throws Exception {
        when(reservationFacade.createReservation(any()))
                .thenThrow(new InvalidReservationException("Room 101 is already booked for an overlapping date range"));

        mockMvc.perform(post("/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validCashPayload()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_RESERVATION"))
                .andExpect(jsonPath("$.detail").value("Room 101 is already booked for an overlapping date range"));
    }

    @Test
    void facadeThrowsInvalidPaymentReference_returns400_invalidPaymentReference() throws Exception {
        when(reservationFacade.createReservation(any()))
                .thenThrow(new InvalidPaymentReferenceException("paymentReference is required when paymentMode is CREDIT_CARD"));

        mockMvc.perform(post("/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validCashPayload()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAYMENT_REFERENCE"));
    }

    @Test
    void facadeThrowsCreditCardRejected_returns422() throws Exception {
        when(reservationFacade.createReservation(any()))
                .thenThrow(new CreditCardPaymentRejectedException("Credit-card payment rejected for paymentReference=CC-REF-1"));

        mockMvc.perform(post("/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validCashPayload()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CREDIT_CARD_PAYMENT_REJECTED"));
    }

    @Test
    void facadeThrowsCreditCardServiceException_returns502() throws Exception {
        when(reservationFacade.createReservation(any()))
                .thenThrow(new CreditCardPaymentServiceException("credit-card-payment-service is unavailable"));

        mockMvc.perform(post("/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validCashPayload()))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("CREDIT_CARD_PAYMENT_SERVICE_UNAVAILABLE"));
    }

    @Test
    void facadeThrowsUnexpectedRuntimeException_returns500_internalError() throws Exception {
        when(reservationFacade.createReservation(any()))
                .thenThrow(new RuntimeException("boom"));

        mockMvc.perform(post("/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validCashPayload()))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred"));
    }

    private static String validCashPayload() {
        return """
                {
                  "customerName": "Alice",
                  "roomNumber": 101,
                  "startDate": "2099-06-01",
                  "endDate": "2099-06-03",
                  "roomSegment": "SMALL",
                  "paymentMode": "CASH"
                }
                """;
    }
}
