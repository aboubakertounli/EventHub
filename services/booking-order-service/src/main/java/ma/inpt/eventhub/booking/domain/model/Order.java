package ma.inpt.eventhub.booking.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import ma.inpt.eventhub.booking.domain.event.DomainEvent;
import ma.inpt.eventhub.booking.domain.event.LatePaymentReceived;
import ma.inpt.eventhub.booking.domain.event.OrderExpired;
import ma.inpt.eventhub.booking.domain.event.PaymentDeclined;
import ma.inpt.eventhub.booking.domain.event.PaymentRecorded;
import ma.inpt.eventhub.booking.domain.event.PaymentRequested;
import ma.inpt.eventhub.booking.domain.event.RefundRecorded;
import ma.inpt.eventhub.booking.domain.event.RefundRequested;
import ma.inpt.eventhub.booking.domain.event.SeatsHeld;
import ma.inpt.eventhub.booking.domain.event.SeatsReleased;
import ma.inpt.eventhub.booking.domain.event.TicketCheckedIn;
import ma.inpt.eventhub.booking.domain.event.TicketsIssued;
import ma.inpt.eventhub.booking.domain.state.OrderStates;

/**
 * Event-sourced booking order aggregate. Never constructed directly: rebuilt from its event
 * stream via {@link OrderFactory}. Command methods validate the current state (throwing on
 * illegal transitions) and return the resulting events; {@link #apply(DomainEvent)} mutates
 * in-memory state deterministically during replay.
 */
public final class Order {

    private String orderId;
    private String attendeeId;
    private String catalogEventId;
    private String ticketTypeId;
    private int quantity;
    private long unitPriceCents;
    private String currency;
    private OrderStatus status;
    private Instant heldUntil;
    private final List<String> ticketCodes = new ArrayList<>();
    private final Set<String> checkedInCodes = new HashSet<>();
    private long version;

    Order() {
        // package-private: only OrderFactory rebuilds instances
    }

    // ---------------------------------------------------------------------
    // Commands (guarded by the state pattern, produce events)
    // ---------------------------------------------------------------------

    /** Open a brand-new order holding seats. Must be applied to a fresh (version 0) aggregate. */
    public SeatsHeld hold(UUID eventId, Instant now, String orderId, String attendeeId,
                          String catalogEventId, String ticketTypeId, int quantity,
                          Money unitPrice, Instant heldUntil) {
        if (version != 0 || status != null) {
            throw new IllegalStateException("hold() may only start a new order stream");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        return new SeatsHeld(eventId, now, orderId, attendeeId, catalogEventId, ticketTypeId,
                quantity, unitPrice.cents(), unitPrice.currency(), heldUntil);
    }

    public PaymentRequested requestPayment(UUID eventId, Instant now, String idempotencyKey) {
        state().pay();
        return new PaymentRequested(eventId, now, orderId, totalAmount().cents(), currency,
                idempotencyKey);
    }

    public PaymentRecorded recordPayment(UUID eventId, Instant now, String providerRef) {
        if (state().paymentAccepted() != OrderStatus.FULFILLED) {
            throw state().illegal("recordPayment");
        }
        return new PaymentRecorded(eventId, now, orderId, ticketTypeId, quantity, providerRef,
                totalAmount().cents(), currency);
    }

    public TicketsIssued issueTickets(UUID eventId, Instant now, List<String> codes) {
        if (status != OrderStatus.FULFILLED) {
            throw state().illegal("issueTickets");
        }
        return new TicketsIssued(eventId, now, orderId, catalogEventId, ticketTypeId, attendeeId,
                codes);
    }

    public PaymentDeclined declinePayment(UUID eventId, Instant now, String reason) {
        state().paymentDeclined();
        return new PaymentDeclined(eventId, now, orderId, reason);
    }

    public SeatsReleased releaseSeats(UUID eventId, Instant now, String reason) {
        return new SeatsReleased(eventId, now, orderId, ticketTypeId, quantity, reason);
    }

    public OrderExpired expire(UUID eventId, Instant now) {
        state().expire();
        return new OrderExpired(eventId, now, orderId);
    }

    public LatePaymentReceived recordLatePayment(UUID eventId, Instant now, String providerRef,
                                                 Money amount) {
        if (state().paymentAccepted() != OrderStatus.REFUND_PENDING) {
            throw state().illegal("recordLatePayment");
        }
        return new LatePaymentReceived(eventId, now, orderId, providerRef, amount.cents(),
                amount.currency());
    }

    public RefundRequested requestRefund(UUID eventId, Instant now, Money amount, String reason) {
        state().requestRefund();
        return new RefundRequested(eventId, now, orderId, amount.cents(), amount.currency(), reason);
    }

    public RefundRecorded recordRefund(UUID eventId, Instant now, String providerRef, Money amount,
                                       int refundedQuantity) {
        state().refundCompleted();
        return new RefundRecorded(eventId, now, orderId, ticketTypeId, refundedQuantity, providerRef,
                amount.cents(), amount.currency());
    }

    public TicketCheckedIn checkIn(UUID eventId, Instant now, String ticketCode, String gate) {
        if (status != OrderStatus.FULFILLED) {
            throw state().illegal("checkIn");
        }
        if (!ticketCodes.contains(ticketCode)) {
            throw new IllegalArgumentException("Unknown ticket code for order: " + ticketCode);
        }
        if (checkedInCodes.contains(ticketCode)) {
            throw new IllegalStateException("Ticket already checked in: " + ticketCode);
        }
        return new TicketCheckedIn(eventId, now, orderId, ticketCode, gate);
    }

    // ---------------------------------------------------------------------
    // Replay
    // ---------------------------------------------------------------------

    public void apply(DomainEvent event) {
        switch (event) {
            case SeatsHeld e -> {
                this.orderId = e.orderId();
                this.attendeeId = e.attendeeId();
                this.catalogEventId = e.catalogEventId();
                this.ticketTypeId = e.ticketTypeId();
                this.quantity = e.quantity();
                this.unitPriceCents = e.unitPriceCents();
                this.currency = e.currency();
                this.heldUntil = e.heldUntil();
                this.status = OrderStatus.HELD;
            }
            case PaymentRequested ignored -> this.status = OrderStatus.PAYMENT_PENDING;
            case PaymentRecorded ignored -> this.status = OrderStatus.FULFILLED;
            case PaymentDeclined ignored -> this.status = OrderStatus.FAILED;
            case TicketsIssued e -> this.ticketCodes.addAll(e.ticketCodes());
            case OrderExpired ignored -> this.status = OrderStatus.EXPIRED;
            case LatePaymentReceived ignored -> this.status = OrderStatus.REFUND_PENDING;
            case RefundRequested ignored -> this.status = OrderStatus.REFUND_PENDING;
            case RefundRecorded ignored -> this.status = OrderStatus.REFUNDED;
            case TicketCheckedIn e -> this.checkedInCodes.add(e.ticketCode());
            default -> {
                // SeatsReleased is an inventory side-effect only; InventoryOpened is not an
                // order event. Neither changes order status.
            }
        }
        this.version++;
    }

    private ma.inpt.eventhub.booking.domain.state.OrderState state() {
        return OrderStates.of(status);
    }

    private Money totalAmount() {
        return new Money(unitPriceCents, currency).times(quantity);
    }

    // ---------------------------------------------------------------------
    // Accessors
    // ---------------------------------------------------------------------

    public String orderId() {
        return orderId;
    }

    public String attendeeId() {
        return attendeeId;
    }

    public String catalogEventId() {
        return catalogEventId;
    }

    public String ticketTypeId() {
        return ticketTypeId;
    }

    public int quantity() {
        return quantity;
    }

    public long unitPriceCents() {
        return unitPriceCents;
    }

    public String currency() {
        return currency;
    }

    public Money unitPrice() {
        return new Money(unitPriceCents, currency);
    }

    public Money total() {
        return totalAmount();
    }

    public OrderStatus status() {
        return status;
    }

    public Instant heldUntil() {
        return heldUntil;
    }

    public List<String> ticketCodes() {
        return List.copyOf(ticketCodes);
    }

    public Set<String> checkedInCodes() {
        return Set.copyOf(checkedInCodes);
    }

    public long version() {
        return version;
    }
}
