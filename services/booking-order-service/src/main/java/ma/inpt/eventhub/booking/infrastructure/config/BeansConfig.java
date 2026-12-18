package ma.inpt.eventhub.booking.infrastructure.config;

import io.micrometer.core.instrument.MeterRegistry;
import io.minio.MinioClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import ma.inpt.eventhub.booking.application.BookingApplicationService;
import ma.inpt.eventhub.booking.application.port.CheckpointPort;
import ma.inpt.eventhub.booking.application.port.ClockPort;
import ma.inpt.eventhub.booking.application.port.DashboardProjectionPort;
import ma.inpt.eventhub.booking.application.port.EventStore;
import ma.inpt.eventhub.booking.application.port.IdGenerator;
import ma.inpt.eventhub.booking.application.port.OrderIndexPort;
import ma.inpt.eventhub.booking.application.port.OutboxPort;
import ma.inpt.eventhub.booking.application.port.ProcessedEventPort;
import ma.inpt.eventhub.booking.application.port.QrStoragePort;
import ma.inpt.eventhub.booking.application.port.StockRepository;
import ma.inpt.eventhub.booking.application.port.TicketCodeGenerator;
import ma.inpt.eventhub.booking.application.port.TicketLookupPort;
import ma.inpt.eventhub.booking.application.port.TraceContextPort;
import ma.inpt.eventhub.booking.domain.refund.AttendeeRefundPolicy;
import ma.inpt.eventhub.booking.domain.refund.OrganizerCancelRefundPolicy;
import ma.inpt.eventhub.booking.domain.refund.RefundPolicy;

/** Wires the framework-free application service and infrastructure singletons. */
@Configuration
public class BeansConfig {

    @Bean
    public RefundPolicy attendeeRefundPolicy() {
        return new AttendeeRefundPolicy();
    }

    @Bean
    public RefundPolicy organizerRefundPolicy() {
        return new OrganizerCancelRefundPolicy();
    }

    @Bean
    public MinioClient minioClient(BookingProperties properties) {
        BookingProperties.Minio minio = properties.getMinio();
        return MinioClient.builder()
                .endpoint(minio.getEndpoint())
                .credentials(minio.getAccessKey(), minio.getSecretKey())
                .build();
    }

    @Bean
    public BookingApplicationService bookingApplicationService(
            EventStore eventStore,
            StockRepository stockRepository,
            OutboxPort outbox,
            OrderIndexPort orderIndex,
            ProcessedEventPort processedEvents,
            TicketLookupPort ticketLookup,
            DashboardProjectionPort dashboard,
            CheckpointPort checkpoint,
            ClockPort clock,
            IdGenerator idGenerator,
            TicketCodeGenerator ticketCodeGenerator,
            QrStoragePort qrStorage,
            TraceContextPort traceContext,
            RefundPolicy attendeeRefundPolicy,
            RefundPolicy organizerRefundPolicy,
            BookingProperties properties,
            MeterRegistry meterRegistry) {
        return new BookingApplicationService(eventStore, stockRepository, outbox, orderIndex,
                processedEvents, ticketLookup, dashboard, checkpoint, clock, idGenerator,
                ticketCodeGenerator, qrStorage, traceContext, attendeeRefundPolicy,
                organizerRefundPolicy, properties.getHoldTtl(), meterRegistry);
    }
}
