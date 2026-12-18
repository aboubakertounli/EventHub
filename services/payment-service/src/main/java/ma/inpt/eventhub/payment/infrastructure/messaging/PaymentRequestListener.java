package ma.inpt.eventhub.payment.infrastructure.messaging;

import java.io.IOException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;

import ma.inpt.eventhub.contracts.MessageTypes;
import ma.inpt.eventhub.payment.application.UnprocessableRequestException;
import ma.inpt.eventhub.payment.application.port.in.RequestPaymentUseCase;
import ma.inpt.eventhub.payment.application.port.in.RequestRefundUseCase;
import ma.inpt.eventhub.payment.infrastructure.messaging.InboundMessages.RequestPaymentMessage;
import ma.inpt.eventhub.payment.infrastructure.messaging.InboundMessages.RequestRefundMessage;

/**
 * Inbound adapter: RabbitMQ -> use cases.
 *
 * <p>Failure handling: malformed / unprocessable messages are rejected straight to the DLQ; any other exception
 * (database down, refund provider unavailable...) is retried by the listener container, then dead-lettered.
 */
@Component
public class PaymentRequestListener {

    private static final Logger log = LoggerFactory.getLogger(PaymentRequestListener.class);

    private final ObjectMapper objectMapper;
    private final RequestPaymentUseCase requestPayment;
    private final RequestRefundUseCase requestRefund;

    public PaymentRequestListener(ObjectMapper objectMapper, RequestPaymentUseCase requestPayment,
                                  RequestRefundUseCase requestRefund) {
        this.objectMapper = objectMapper;
        this.requestPayment = requestPayment;
        this.requestRefund = requestRefund;
    }

    @RabbitListener(queues = "${eventhub.messaging.queue:payment-service.requests}")
    public void onMessage(Message message) {
        IncomingMessage incoming = IncomingMessage.parse(message, objectMapper);
        try {
            switch (incoming.type()) {
                case MessageTypes.REQUEST_PAYMENT -> requestPayment.handle(
                        objectMapper.treeToValue(incoming.body(), RequestPaymentMessage.class)
                                .toCommand(incoming.eventId()));
                case MessageTypes.REQUEST_REFUND -> requestRefund.handle(
                        objectMapper.treeToValue(incoming.body(), RequestRefundMessage.class)
                                .toCommand(incoming.eventId()));
                default -> throw new MalformedMessageException("Unsupported messageType " + incoming.type());
            }
        } catch (IOException e) {
            throw new MalformedMessageException("Cannot read " + incoming.type(), e);
        } catch (UnprocessableRequestException | IllegalArgumentException e) {
            throw new MalformedMessageException("Invalid " + incoming.type() + ": " + e.getMessage(), e);
        }
        log.debug("Handled {} {}", incoming.type(), incoming.eventId());
    }
}