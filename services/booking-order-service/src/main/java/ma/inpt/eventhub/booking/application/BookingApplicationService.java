package ma.inpt.eventhub.booking.application;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.transaction.annotation.Transactional;

import ma.inpt.eventhub.booking.application.port.CheckpointPort;
import ma.inpt.eventhub.booking.application.port.ClockPort;
import ma.inpt.eventhub.booking.application.port.DashboardProjectionPort;
import ma.inpt.eventhub.booking.application.port.DashboardRow;
import ma.inpt.eventhub.booking.application.port.EventStore;
import ma.inpt.eventhub.booking.application.port.IdGenerator;
import ma.inpt.eventhub.booking.application.port.JournalEntry;
import ma.inpt.eventhub.booking.application.port.OrderIndexEntry;
import ma.inpt.eventhub.booking.application.port.OrderIndexPort;
import ma.inpt.eventhub.booking.application.port.OutboxPort;
import ma.inpt.eventhub.booking.application.port.ProcessedEventPort;
import ma.inpt.eventhub.booking.application.port.QrStoragePort;
import ma.inpt.eventhub.booking.application.port.StockLine;
import ma.inpt.eventhub.booking.application.port.StockRepository;
import ma.inpt.eventhub.booking.application.port.TicketCodeGenerator;
import ma.inpt.eventhub.booking.application.port.TicketLookupPort;
import ma.inpt.eventhub.booking.application.port.TicketRecord;
import ma.inpt.eventhub.booking.application.port.TraceContextPort;
import ma.inpt.eventhub.booking.application.port.message.RequestPaymentPayload;
import ma.inpt.eventhub.booking.application.port.message.RequestRefundPayload;
import ma.inpt.eventhub.booking.application.port.message.TicketIssuedPayload;
import ma.inpt.eventhub.booking.domain.event.DomainEvent;
import ma.inpt.eventhub.booking.domain.event.InventoryOpened;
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
import ma.inpt.eventhub.booking.domain.exception.OversellException;
import ma.inpt.eventhub.booking.domain.model.Inventory;
import ma.inpt.eventhub.booking.domain.model.Money;
import ma.inpt.eventhub.booking.domain.model.Order;
import ma.inpt.eventhub.booking.domain.model.OrderFactory;
import ma.inpt.eventhub.booking.domain.model.OrderStatus;
import ma.inpt.eventhub.booking.domain.refund.RefundPolicy;

/**
 * Application service orchestrating every booking use case on top of the event-sourced domain.
 * Each public method runs in a single transaction (see {@code TransactionalBookingService} proxy
 * configuration); the event append, stock mutation, index upsert and outbox insert all commit
 * atomically.
 */
@Transactional
public class BookingApplicationService {

    public static final String DASHBOARD_PROJECTION = "dashboard";
    private static final int EXPIRY_BATCH = 100;
    private static final int REPLAY_PAGE = 500;

    // Routing keys (exchange: eventhub.integration)
    public static final String RK_REQUEST_PAYMENT = "request.payment";
    public static final String RK_REQUEST_REFUND = "request.refund";
    public static final String RK_TICKET_ISSUED = "ticket.issued";

    private final EventStore eventStore;
    private final StockRepository stockRepo;
    private final OutboxPort outbox;
    private final OrderIndexPort index;
    private final ProcessedEventPort processed;
    private final TicketLookupPort ticketLookup;
    private final DashboardProjectionPort dashboard;
    private final CheckpointPort checkpoint;
    private final ClockPort clock;
    private final IdGenerator ids;
    private final TicketCodeGenerator ticketCodes;
    private final QrStoragePort qrStorage;
    private final TraceContextPort trace;
    private final RefundPolicy attendeeRefundPolicy;
    private final RefundPolicy organizerRefundPolicy;
    private final Duration holdTtl;

    private final Timer holdTimer;
    private final Counter paymentRequestedCounter;
    private final MeterRegistry registry;

    public BookingApplicationService(EventStore eventStore, StockRepository stockRepo,
                                     OutboxPort outbox, OrderIndexPort index,
                                     ProcessedEventPort processed, TicketLookupPort ticketLookup,
                                     DashboardProjectionPort dashboard, CheckpointPort checkpoint,
                                     ClockPort clock, IdGenerator ids, TicketCodeGenerator ticketCodes,
                                     QrStoragePort qrStorage, TraceContextPort trace,
                                     RefundPolicy attendeeRefundPolicy, RefundPolicy organizerRefundPolicy,
                                     Duration holdTtl, MeterRegistry registry) {
        this.eventStore = eventStore;
        this.stockRepo = stockRepo;
        this.outbox = outbox;
        this.index = index;
        this.processed = processed;
        this.ticketLookup = ticketLookup;
        this.dashboard = dashboard;
        this.checkpoint = checkpoint;
        this.clock = clock;
        this.ids = ids;
        this.ticketCodes = ticketCodes;
        this.qrStorage = qrStorage;
        this.trace = trace;
        this.attendeeRefundPolicy = attendeeRefundPolicy;
        this.organizerRefundPolicy = organizerRefundPolicy;
        this.holdTtl = holdTtl;
        this.registry = registry;
        this.holdTimer = Timer.builder("booking_hold_duration_seconds")
                .description("Time to evaluate and persist a seat hold")
                .publishPercentileHistogram()
                .register(registry);
        this.paymentRequestedCounter = Counter.builder("booking_payment_requested_total")
                .description("Number of payment requests emitted")
                .register(registry);
    }

    // ---------------------------------------------------------------------
    // Inventory
    // ---------------------------------------------------------------------

    public void openInventory(OpenInventoryCommand cmd) {
        Instant now = clock.now();
        String tp = trace.currentTraceparent();
        for (OpenInventoryCommand.TicketType tt : cmd.ticketTypes()) {
            if (stockRepo.exists(tt.ticketTypeId())) {
                continue; // idempotent: inventory already opened
            }
            stockRepo.open(new StockLine(tt.ticketTypeId(), cmd.catalogEventId(), cmd.organizerId(),
                    tt.capacity(), 0, 0, tt.priceCents(), tt.currency(), cmd.eventStartsAt(), 0));
            InventoryOpened opened = new InventoryOpened(ids.newEventId(), now, cmd.catalogEventId(),
                    tt.ticketTypeId(), cmd.organizerId(), tt.capacity(), tt.priceCents(),
                    tt.currency(), cmd.eventStartsAt());
            eventStore.append(inventoryStream(tt.ticketTypeId()), 0, List.of(opened), tp);
        }
    }

    // ---------------------------------------------------------------------
    // Hold
    // ---------------------------------------------------------------------

    public HoldResult hold(HoldSeatsCommand cmd) {
        Timer.Sample sample = Timer.start(registry);
        try {
            if (cmd.quantity() <= 0) {
                return HoldResult.rejected("quantity must be positive");
            }
            Optional<StockLine> maybeStock = stockRepo.lockAndGet(cmd.ticketTypeId());
            if (maybeStock.isEmpty()) {
                return HoldResult.rejected("unknown ticket type: " + cmd.ticketTypeId());
            }
            StockLine stock = maybeStock.get();
            Inventory afterHold;
            try {
                afterHold = stock.inventory().hold(cmd.quantity());
            } catch (OversellException e) {
                return HoldResult.rejected("sold out: only " + stock.inventory().available()
                        + " seats available");
            }

            Instant now = clock.now();
            Instant heldUntil = now.plus(holdTtl);
            String orderId = ids.newOrderId();
            String tp = trace.currentTraceparent();

            Order order = OrderFactory.empty();
            SeatsHeld held = order.hold(ids.newEventId(), now, orderId, cmd.attendeeId(),
                    cmd.catalogEventId(), cmd.ticketTypeId(), cmd.quantity(), stock.unitPrice(),
                    heldUntil);

            eventStore.append(orderId, 0, List.of(held), tp);
            stockRepo.save(stock.withInventory(afterHold));
            index.upsert(new OrderIndexEntry(orderId, cmd.catalogEventId(), cmd.ticketTypeId(),
                    cmd.quantity(), OrderStatus.HELD, heldUntil, cmd.attendeeId()));
            return HoldResult.accepted(orderId);
        } finally {
            sample.stop(holdTimer);
        }
    }

    // ---------------------------------------------------------------------
    // Payment saga
    // ---------------------------------------------------------------------

    public void requestPayment(String orderId) {
        Order order = loadOrder(orderId);
        Instant now = clock.now();
        String tp = trace.currentTraceparent();
        long expected = order.version();
        String idempotencyKey = orderId; // one charge per order
        PaymentRequested requested = order.requestPayment(ids.newEventId(), now, idempotencyKey);
        eventStore.append(orderId, expected, List.of(requested), tp);
        index.updateStatus(orderId, OrderStatus.PAYMENT_PENDING);
        outbox.enqueue(orderId, RK_REQUEST_PAYMENT, RequestPaymentPayload.of(
                ids.newEventId(), now, orderId, order.attendeeId(), requested.amountCents(),
                requested.currency(), idempotencyKey), tp);
        paymentRequestedCounter.increment();
    }

    public void applyPaymentCompleted(UUID integrationEventId, String orderId, String providerRef,
                                      long amountCents, String currency) {
        if (!processed.tryMarkProcessed("payment.completed", integrationEventId)) {
            return;
        }
        Order order = loadOrder(orderId);
        Instant now = clock.now();
        String tp = trace.currentTraceparent();
        long expected = order.version();

        if (order.status() == OrderStatus.EXPIRED) {
            // Late payment: capture happened after expiry; money must be refunded.
            Money amount = new Money(amountCents, currency);
            LatePaymentReceived late = order.recordLatePayment(ids.newEventId(), now, providerRef,
                    amount);
            RefundRequested refund = new RefundRequested(ids.newEventId(), now, orderId, amountCents,
                    currency, "late-payment-after-expiry");
            eventStore.append(orderId, expected, List.of(late, refund), tp);
            index.updateStatus(orderId, OrderStatus.REFUND_PENDING);
            outbox.enqueue(orderId, RK_REQUEST_REFUND, RequestRefundPayload.of(
                    ids.newEventId(), now, orderId, paymentIdFor(orderId), amountCents, currency,
                    "late-payment-after-expiry"), tp);
            terminal("late_refund");
            return;
        }

        PaymentRecorded recorded = order.recordPayment(ids.newEventId(), now, providerRef);
        order.apply(recorded);
        List<String> codes = new ArrayList<>();
        for (int i = 0; i < order.quantity(); i++) {
            codes.add(ticketCodes.generate());
        }
        TicketsIssued issued = order.issueTickets(ids.newEventId(), now, codes);
        eventStore.append(orderId, expected, List.of(recorded, issued), tp);

        // Confirm inventory (held -> sold) in the same transaction.
        StockLine stock = stockRepo.lockAndGet(order.ticketTypeId()).orElseThrow();
        stockRepo.save(stock.withInventory(stock.inventory().confirm(order.quantity())));

        index.updateStatus(orderId, OrderStatus.FULFILLED);
        for (String code : codes) {
            ticketLookup.insert(new TicketRecord(code, orderId, order.catalogEventId(),
                    order.ticketTypeId(), order.attendeeId(), false));
        }
        outbox.enqueue(orderId, RK_TICKET_ISSUED, TicketIssuedPayload.of(
                ids.newEventId(), now, orderId, order.catalogEventId(), order.ticketTypeId(),
                order.attendeeId(), codes), tp);
        terminal("completed");
    }

    public void applyPaymentDeclined(UUID integrationEventId, String orderId, String reason) {
        if (!processed.tryMarkProcessed("payment.declined", integrationEventId)) {
            return;
        }
        Order order = loadOrder(orderId);
        Instant now = clock.now();
        String tp = trace.currentTraceparent();
        long expected = order.version();

        PaymentDeclined declined = order.declinePayment(ids.newEventId(), now, reason);
        SeatsReleased released = order.releaseSeats(ids.newEventId(), now, "payment-declined");
        eventStore.append(orderId, expected, List.of(declined, released), tp);

        releaseHeldStock(order.ticketTypeId(), order.quantity());
        index.updateStatus(orderId, OrderStatus.FAILED);
        terminal("declined");
    }

    public void applyPaymentUnavailable(UUID integrationEventId, String orderId) {
        // Provider temporarily unavailable: remain PAYMENT_PENDING and await a later result.
        processed.tryMarkProcessed("payment.unavailable", integrationEventId);
    }

    public void applyRefundCompleted(UUID integrationEventId, String orderId, String providerRef,
                                     long amountCents, String currency) {
        if (!processed.tryMarkProcessed("refund.completed", integrationEventId)) {
            return;
        }
        Order order = loadOrder(orderId);
        Instant now = clock.now();
        String tp = trace.currentTraceparent();
        long expected = order.version();

        // Normal cancellation refunds sold seats; a late-payment refund never sold any.
        int refundedQty = order.ticketCodes().isEmpty() ? 0 : order.quantity();
        Money amount = new Money(amountCents, currency);

        RefundRecorded recorded = order.recordRefund(ids.newEventId(), now, providerRef, amount,
                refundedQty);
        eventStore.append(orderId, expected, List.of(recorded), tp);

        if (refundedQty > 0) {
            StockLine stock = stockRepo.lockAndGet(order.ticketTypeId()).orElseThrow();
            Inventory inv = stock.inventory();
            stockRepo.save(stock.withInventory(
                    new Inventory(inv.capacity(), inv.held(), inv.sold() - refundedQty)));
        }
        index.updateStatus(orderId, OrderStatus.REFUNDED);
    }

    // ---------------------------------------------------------------------
    // Expiry
    // ---------------------------------------------------------------------

    public int expireHolds() {
        List<OrderIndexEntry> due = index.leaseExpirableHolds(clock.now(), EXPIRY_BATCH);
        int expired = 0;
        Instant now = clock.now();
        String tp = trace.currentTraceparent();
        for (OrderIndexEntry entry : due) {
            Order order = loadOrder(entry.orderId());
            if (order.status() != OrderStatus.HELD) {
                continue;
            }
            long expected = order.version();
            OrderExpired expiredEvent = order.expire(ids.newEventId(), now);
            SeatsReleased released = order.releaseSeats(ids.newEventId(), now, "hold-expired");
            eventStore.append(entry.orderId(), expected, List.of(expiredEvent, released), tp);
            releaseHeldStock(order.ticketTypeId(), order.quantity());
            index.updateStatus(entry.orderId(), OrderStatus.EXPIRED);
            expired++;
        }
        return expired;
    }

    // ---------------------------------------------------------------------
    // Cancellation
    // ---------------------------------------------------------------------

    public HoldResult cancelOrder(String orderId, String attendeeId) {
        Order order = loadOrder(orderId);
        if (!order.attendeeId().equals(attendeeId)) {
            return HoldResult.rejected("order does not belong to attendee");
        }
        if (order.status() != OrderStatus.FULFILLED) {
            return HoldResult.rejected("order cannot be cancelled in state " + order.status());
        }
        StockLine stock = stockRepo.get(order.ticketTypeId()).orElseThrow();
        Instant now = clock.now();
        Money refundable = attendeeRefundPolicy.refundableAmount(order.total(), now,
                stock.eventStartsAt());
        if (refundable.isZero()) {
            return HoldResult.rejected("refund window closed (within 48h of event start)");
        }
        String tp = trace.currentTraceparent();
        long expected = order.version();
        RefundRequested refund = order.requestRefund(ids.newEventId(), now, refundable,
                "attendee-cancel");
        eventStore.append(orderId, expected, List.of(refund), tp);
        index.updateStatus(orderId, OrderStatus.REFUND_PENDING);
        outbox.enqueue(orderId, RK_REQUEST_REFUND, RequestRefundPayload.of(
                ids.newEventId(), now, orderId, paymentIdFor(orderId), refundable.cents(),
                refundable.currency(), "attendee-cancel"), tp);
        return HoldResult.accepted(orderId);
    }

    public int cancelEventOrders(UUID integrationEventId, String catalogEventId) {
        if (!processed.tryMarkProcessed("event.cancelled", integrationEventId)) {
            return 0;
        }
        List<OrderIndexEntry> fulfilled = index.findByCatalogEventAndStatus(catalogEventId,
                OrderStatus.FULFILLED);
        Instant now = clock.now();
        String tp = trace.currentTraceparent();
        int count = 0;
        for (OrderIndexEntry entry : fulfilled) {
            Order order = loadOrder(entry.orderId());
            if (order.status() != OrderStatus.FULFILLED) {
                continue;
            }
            StockLine stock = stockRepo.get(order.ticketTypeId()).orElseThrow();
            Money refundable = organizerRefundPolicy.refundableAmount(order.total(), now,
                    stock.eventStartsAt());
            long expected = order.version();
            RefundRequested refund = order.requestRefund(ids.newEventId(), now, refundable,
                    "organizer-cancel");
            eventStore.append(entry.orderId(), expected, List.of(refund), tp);
            index.updateStatus(entry.orderId(), OrderStatus.REFUND_PENDING);
            outbox.enqueue(entry.orderId(), RK_REQUEST_REFUND, RequestRefundPayload.of(
                    ids.newEventId(), now, entry.orderId(), paymentIdFor(entry.orderId()),
                    refundable.cents(), refundable.currency(), "organizer-cancel"), tp);
            count++;
        }
        return count;
    }

    // ---------------------------------------------------------------------
    // Check-in
    // ---------------------------------------------------------------------

    public CheckInResult checkIn(String ticketCode, String gate) {
        Optional<TicketRecord> maybe = ticketLookup.find(ticketCode);
        if (maybe.isEmpty()) {
            return CheckInResult.rejected(ticketCode, "unknown ticket code");
        }
        TicketRecord record = maybe.get();
        if (record.checkedIn()) {
            return CheckInResult.rejected(ticketCode, "ticket already checked in");
        }
        Order order = loadOrder(record.orderId());
        Instant now = clock.now();
        String tp = trace.currentTraceparent();
        long expected = order.version();
        TicketCheckedIn checkedIn = order.checkIn(ids.newEventId(), now, ticketCode, gate);
        eventStore.append(record.orderId(), expected, List.of(checkedIn), tp);
        ticketLookup.markCheckedIn(ticketCode);
        return CheckInResult.ok(ticketCode);
    }

    // ---------------------------------------------------------------------
    // Queries
    // ---------------------------------------------------------------------

    public Optional<OrderView> getOrder(String orderId) {
        return getOrder(orderId, null);
    }

    public Optional<OrderView> getOrder(String orderId, String requesterId) {
        List<DomainEvent> events = eventStore.load(orderId);
        if (events.isEmpty()) {
            return Optional.empty();
        }
        Order order = OrderFactory.rebuild(events);
        if (requesterId != null && !requesterId.equals(order.attendeeId())) {
            return Optional.empty();
        }
        return Optional.of(toView(order));
    }

    public List<OrderView> listOrdersForAttendee(String attendeeId) {
        return index.findByAttendeeId(attendeeId).stream()
                .map(entry -> getOrder(entry.orderId(), attendeeId))
                .flatMap(Optional::stream)
                .toList();
    }

    private static OrderView toView(Order order) {
        return new OrderView(order.orderId(), order.attendeeId(),
                order.catalogEventId(), order.ticketTypeId(), order.quantity(),
                order.unitPriceCents(), order.total().cents(), order.currency(), order.status(),
                order.heldUntil(), order.ticketCodes());
    }

    public OrganizerStats getOrganizerStats(String catalogEventId) {
        List<DashboardRow> rows = dashboard.findByCatalogEvent(catalogEventId);
        int cap = 0;
        int held = 0;
        int sold = 0;
        long revenue = 0;
        for (DashboardRow r : rows) {
            cap += r.capacity();
            held += r.held();
            sold += r.sold();
            revenue += r.revenueCents();
        }
        return new OrganizerStats(catalogEventId, cap, held, sold, revenue, rows);
    }

    public Optional<byte[]> downloadQr(String ticketCode) {
        if (ticketLookup.find(ticketCode).isEmpty()) {
            return Optional.empty();
        }
        return qrStorage.fetchQr(ticketCode);
    }

    // ---------------------------------------------------------------------
    // CQRS dashboard projection
    // ---------------------------------------------------------------------

    /** Catch the dashboard read model up with the journal. Used by the live projector. */
    public int catchUpDashboard() {
        long position = checkpoint.get(DASHBOARD_PROJECTION);
        int projected = 0;
        List<JournalEntry> page = eventStore.loadAllFrom(position, REPLAY_PAGE);
        while (!page.isEmpty()) {
            for (JournalEntry entry : page) {
                dashboard.project(entry.event());
                position = entry.position();
                projected++;
            }
            checkpoint.set(DASHBOARD_PROJECTION, position);
            page = eventStore.loadAllFrom(position, REPLAY_PAGE);
        }
        return projected;
    }

    /** Truncate and fully rebuild the dashboard from position 0. */
    public int replayDashboard() {
        dashboard.reset();
        checkpoint.set(DASHBOARD_PROJECTION, 0);
        return catchUpDashboard();
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private Order loadOrder(String orderId) {
        List<DomainEvent> events = eventStore.load(orderId);
        if (events.isEmpty()) {
            throw new OrderNotFoundException(orderId);
        }
        return OrderFactory.rebuild(events);
    }

    private void releaseHeldStock(String ticketTypeId, int quantity) {
        StockLine stock = stockRepo.lockAndGet(ticketTypeId).orElseThrow();
        stockRepo.save(stock.withInventory(stock.inventory().release(quantity)));
    }

    private void terminal(String outcome) {
        registry.counter("booking_payment_terminal_total", "outcome", outcome).increment();
    }

    private static String inventoryStream(String ticketTypeId) {
        return "inv:" + ticketTypeId;
    }

    /** Deterministic payment id used when requesting a refund for an order. */
    private static UUID paymentIdFor(String orderId) {
        try {
            return UUID.fromString(orderId);
        } catch (IllegalArgumentException e) {
            return UUID.nameUUIDFromBytes(orderId.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }
}
