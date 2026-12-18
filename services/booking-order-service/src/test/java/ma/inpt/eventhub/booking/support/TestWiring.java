package ma.inpt.eventhub.booking.support;

import java.time.Duration;
import java.util.Optional;

import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;

import ma.inpt.eventhub.booking.application.BookingApplicationService;
import ma.inpt.eventhub.booking.application.port.ClockPort;
import ma.inpt.eventhub.booking.application.port.QrStoragePort;
import ma.inpt.eventhub.booking.application.port.TraceContextPort;
import ma.inpt.eventhub.booking.domain.refund.AttendeeRefundPolicy;
import ma.inpt.eventhub.booking.domain.refund.OrganizerCancelRefundPolicy;
import ma.inpt.eventhub.booking.infrastructure.persistence.EventSerializer;
import ma.inpt.eventhub.booking.infrastructure.persistence.JdbcCheckpoint;
import ma.inpt.eventhub.booking.infrastructure.persistence.JdbcDashboardProjection;
import ma.inpt.eventhub.booking.infrastructure.persistence.JdbcEventStore;
import ma.inpt.eventhub.booking.infrastructure.persistence.JdbcOrderIndexRepository;
import ma.inpt.eventhub.booking.infrastructure.persistence.JdbcOutboxRepository;
import ma.inpt.eventhub.booking.infrastructure.persistence.JdbcProcessedEvents;
import ma.inpt.eventhub.booking.infrastructure.persistence.JdbcStockRepository;
import ma.inpt.eventhub.booking.infrastructure.persistence.JdbcTicketLookupRepository;
import ma.inpt.eventhub.booking.infrastructure.system.RandomTicketCodeGenerator;
import ma.inpt.eventhub.booking.infrastructure.system.UuidIdGenerator;

/** Real adapters against Testcontainers PostgreSQL, no Spring context. */
public final class TestWiring implements AutoCloseable {

    public final HikariDataSource dataSource;
    public final JdbcTemplate jdbc;
    public final BookingApplicationService service;
    public final TransactionTemplate tx;

    private TestWiring(HikariDataSource dataSource, JdbcTemplate jdbc,
                       BookingApplicationService service, TransactionTemplate tx) {
        this.dataSource = dataSource;
        this.jdbc = jdbc;
        this.service = service;
        this.tx = tx;
    }

    public static TestWiring create(PostgreSQLContainer<?> pg) {
        HikariConfig cfg = new HikariConfig();
        cfg.setJdbcUrl(pg.getJdbcUrl());
        cfg.setUsername(pg.getUsername());
        cfg.setPassword(pg.getPassword());
        cfg.setMaximumPoolSize(32);
        HikariDataSource ds = new HikariDataSource(cfg);

        Flyway.configure().dataSource(ds).locations("classpath:db/migration").load().migrate();

        JdbcTemplate jdbcTemplate = new JdbcTemplate(ds);
        JdbcClient jdbcClient = JdbcClient.create(ds);
        var mapper = JsonMapper.builder()
                .addModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build();

        EventSerializer serializer = new EventSerializer(mapper);
        ClockPort clock = java.time.Instant::now;
        QrStoragePort qr = code -> Optional.empty();
        TraceContextPort trace = () -> null;

        BookingApplicationService service = new BookingApplicationService(
                new JdbcEventStore(jdbcTemplate, serializer),
                new JdbcStockRepository(jdbcClient),
                new JdbcOutboxRepository(jdbcTemplate, mapper),
                new JdbcOrderIndexRepository(jdbcClient),
                new JdbcProcessedEvents(jdbcTemplate),
                new JdbcTicketLookupRepository(jdbcClient),
                new JdbcDashboardProjection(jdbcClient),
                new JdbcCheckpoint(jdbcTemplate),
                clock, new UuidIdGenerator(), new RandomTicketCodeGenerator(), qr, trace,
                new AttendeeRefundPolicy(), new OrganizerCancelRefundPolicy(),
                Duration.ofMinutes(10), new SimpleMeterRegistry());

        TransactionTemplate tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        return new TestWiring(ds, jdbcTemplate, service, tx);
    }

    @Override
    public void close() {
        dataSource.close();
    }
}
