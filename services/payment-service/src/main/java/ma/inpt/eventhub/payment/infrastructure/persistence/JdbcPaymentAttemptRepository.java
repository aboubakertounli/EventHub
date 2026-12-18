package ma.inpt.eventhub.payment.infrastructure.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import ma.inpt.eventhub.payment.application.port.out.PaymentAttemptRepository;
import ma.inpt.eventhub.payment.domain.AttemptKind;
import ma.inpt.eventhub.payment.domain.AttemptStatus;
import ma.inpt.eventhub.payment.domain.PaymentAttempt;

@Repository
public class JdbcPaymentAttemptRepository implements PaymentAttemptRepository {

    private final JdbcClient jdbc;

    public JdbcPaymentAttemptRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public PaymentAttempt insertIfAbsent(PaymentAttempt a) {
        jdbc.sql("""
                INSERT INTO payment_attempts
                    (id, kind, order_id, related_payment_id, amount_cents, currency, status, provider_ref,
                     failure_reason, request_event_id, created_at, updated_at)
                VALUES (:id, :kind, :orderId, :relatedPaymentId, :amount, :currency, :status, :providerRef,
                        :failureReason, :requestEventId, :createdAt, :updatedAt)
                ON CONFLICT (request_event_id) DO NOTHING
                """)
                .param("id", a.id())
                .param("kind", a.kind().name())
                .param("orderId", a.orderId())
                .param("relatedPaymentId", a.relatedPaymentId(), java.sql.Types.OTHER)
                .param("amount", a.amountCents())
                .param("currency", a.currency())
                .param("status", a.status().name())
                .param("providerRef", a.providerRef())
                .param("failureReason", a.failureReason())
                .param("requestEventId", a.requestEventId())
                .param("createdAt", Timestamps.toDb(a.createdAt()))
                .param("updatedAt", Timestamps.toDb(a.updatedAt()))
                .update();
        return jdbc.sql("SELECT * FROM payment_attempts WHERE request_event_id = :id")
                .param("id", a.requestEventId())
                .query(JdbcPaymentAttemptRepository::map)
                .optional()
                .orElseThrow(() -> new IllegalStateException("Attempt vanished for request " + a.requestEventId()));
    }

    @Override
    public void save(PaymentAttempt a) {
        int updated = jdbc.sql("""
                UPDATE payment_attempts
                   SET status = :status, provider_ref = :providerRef, failure_reason = :failureReason,
                       updated_at = :updatedAt
                 WHERE id = :id
                """)
                .param("status", a.status().name())
                .param("providerRef", a.providerRef())
                .param("failureReason", a.failureReason())
                .param("updatedAt", Timestamps.toDb(a.updatedAt()))
                .param("id", a.id())
                .update();
        if (updated != 1) {
            throw new IllegalStateException("Payment attempt not found: " + a.id());
        }
    }

    @Override
    public Optional<PaymentAttempt> findById(UUID id) {
        return jdbc.sql("SELECT * FROM payment_attempts WHERE id = :id")
                .param("id", id)
                .query(JdbcPaymentAttemptRepository::map)
                .optional();
    }

    @Override
    public Optional<PaymentAttempt> findCompletedPayment(String orderId) {
        return jdbc.sql("""
                SELECT * FROM payment_attempts
                 WHERE order_id = :orderId AND kind = 'PAYMENT' AND status = 'COMPLETED'
                 ORDER BY created_at DESC
                 LIMIT 1
                """)
                .param("orderId", orderId)
                .query(JdbcPaymentAttemptRepository::map)
                .optional();
    }

    @Override
    public Optional<PaymentAttempt> findCompletedRefund(UUID paymentId) {
        return jdbc.sql("""
                SELECT * FROM payment_attempts
                 WHERE related_payment_id = :paymentId AND kind = 'REFUND' AND status = 'COMPLETED'
                 ORDER BY created_at DESC
                 LIMIT 1
                """)
                .param("paymentId", paymentId)
                .query(JdbcPaymentAttemptRepository::map)
                .optional();
    }

    private static PaymentAttempt map(ResultSet rs, int rowNum) throws SQLException {
        return PaymentAttempt.restore(
                rs.getObject("id", UUID.class),
                AttemptKind.valueOf(rs.getString("kind")),
                rs.getString("order_id"),
                rs.getObject("related_payment_id", UUID.class),
                rs.getLong("amount_cents"),
                rs.getString("currency"),
                rs.getObject("request_event_id", UUID.class),
                AttemptStatus.valueOf(rs.getString("status")),
                rs.getString("provider_ref"),
                rs.getString("failure_reason"),
                Timestamps.read(rs, "created_at"),
                Timestamps.read(rs, "updated_at"));
    }
}