package com.cgi.reservation.models;

import com.cgi.reservation.models.enums.PaymentMode;
import com.cgi.reservation.models.enums.ReservationStatus;
import com.cgi.reservation.models.enums.RoomSegment;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "reservation")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Reservation {

    /**
     * Sequence starts at 4_000_000 so generated ids are always 7 digits — matches the spec's
     * 8-char business id format once prefixed with "P" in {@link com.cgi.reservation.mapper.ReservationMapper}.
     * allocationSize=1 keeps ids contiguous (no 50-step jumps from Hibernate's default pool).
     */
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "reservation_seq")
    @SequenceGenerator(name = "reservation_seq", sequenceName = "reservation_seq",
            initialValue = 4_000_000, allocationSize = 1)
    @Column(name = "reservation_id", nullable = false, updatable = false)
    private Long reservationId;

    @Column(name = "customer_name", nullable = false)
    private String customerName;

    @Column(name = "room_number", nullable = false)
    private int roomNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "room_segment", nullable = false, length = 20)
    private RoomSegment roomSegment;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_mode", nullable = false, length = 20)
    private PaymentMode paymentMode;

    @Column(name = "payment_reference")
    private String paymentReference;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ReservationStatus status;

    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @Builder.Default
    @Column(name = "amount_received", nullable = false, precision = 12, scale = 2)
    private BigDecimal amountReceived = BigDecimal.ZERO;

    @Version
    @Column(name = "version")
    private Long version;

    @Setter(AccessLevel.NONE)
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Setter(AccessLevel.NONE)
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.amountReceived == null) {
            this.amountReceived = BigDecimal.ZERO;
        }
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    /**
     * True when the accrued amount covers the total due. Used by the bank-transfer
     * confirmation flow and the auto-cancel job.
     */
    public boolean isFullyPaid() {
        return amountReceived != null
                && totalAmount != null
                && amountReceived.compareTo(totalAmount) >= 0;
    }

    /**
     * Accrues a payment amount onto this reservation. Flips status to CONFIRMED if the
     * reservation is now fully paid and was waiting on payment. Mutation only — the caller's
     * transaction picks it up via Hibernate dirty checking.
     */
    public void applyPaymentReceived(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException(
                    "amount must be a positive value, got: " + amount);
        }
        this.amountReceived = this.amountReceived.add(amount);
        if (this.status == ReservationStatus.PENDING_PAYMENT && isFullyPaid()) {
            this.status = ReservationStatus.CONFIRMED;
        }
    }

    /**
     * Marks this reservation CANCELLED. Used by the bank-transfer auto-cancel job for bookings
     * left unpaid past their payment deadline.
     */
    public void cancel() {
        this.status = ReservationStatus.CANCELLED;
    }
}
