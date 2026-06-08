package com.cgi.reservation.events;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.cgi.reservation.facade.ReservationFacade;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class BankTransferPaymentConsumerTest {

    private final ReservationFacade facade = mock(ReservationFacade.class);
    private final BankTransferPaymentConsumer consumer = new BankTransferPaymentConsumer(facade);

    @Test
    void prefixedReservationId_isParsedAndForwardedToFacade() {
        BankTransferPaymentEvent event = event("1401541457 P4145478");
        consumer.onPaymentEvent(event);
        verify(facade).applyBankTransferPayment(eq(4145478L), eq(event));
    }

    @Test
    void unprefixedReservationId_isParsedAndForwardedToFacade() {
        BankTransferPaymentEvent event = event("1401541457 4145478");
        consumer.onPaymentEvent(event);
        verify(facade).applyBankTransferPayment(eq(4145478L), eq(event));
    }

    @Test
    void emptyDescription_isDroppedWithoutCallingFacade() {
        BankTransferPaymentEvent event = event("");
        assertThatCode(() -> consumer.onPaymentEvent(event)).doesNotThrowAnyException();
        verifyNoInteractions(facade);
    }

    @Test
    void singleTokenDescription_isDroppedWithoutCallingFacade() {
        BankTransferPaymentEvent event = event("only-one-token");
        assertThatCode(() -> consumer.onPaymentEvent(event)).doesNotThrowAnyException();
        verifyNoInteractions(facade);
    }

    @Test
    void nonNumericReservationIdToken_isDroppedWithoutCallingFacade() {
        BankTransferPaymentEvent event = event("1401541457 PABCDEFG");
        assertThatCode(() -> consumer.onPaymentEvent(event)).doesNotThrowAnyException();
        verifyNoInteractions(facade);
    }

    private static BankTransferPaymentEvent event(String description) {
        return new BankTransferPaymentEvent(
                "PAY-1",
                "ACC-1",
                new BigDecimal("100"),
                description);
    }
}
