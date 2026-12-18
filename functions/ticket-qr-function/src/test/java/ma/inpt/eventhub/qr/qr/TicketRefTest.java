package ma.inpt.eventhub.qr.qr;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

class TicketRefTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static JsonNode json(String s) throws Exception {
        return MAPPER.readTree(s);
    }

    @Test
    void contractShapeUsesTheQrObjectKeyAndDerivesTheCodeFromIt() throws Exception {
        var refs = TicketRef.fromMessage(json("""
                {"tickets":[{"ticketId":"%s","ticketTypeId":"%s","qrObjectKey":"tickets/ABC-123.png"}]}
                """.formatted(UUID.randomUUID(), UUID.randomUUID())));

        assertThat(refs).containsExactly(new TicketRef("ABC-123", "tickets/ABC-123.png"));
    }

    @Test
    void explicitCodeWinsAndKeyDefaultsToTicketsSlashCodePng() throws Exception {
        var refs = TicketRef.fromMessage(json("""
                {"tickets":[{"code":"CODE1"},{"ticketCode":"CODE2"}]}
                """));

        assertThat(refs).containsExactly(TicketRef.ofCode("CODE1"), TicketRef.ofCode("CODE2"));
        assertThat(refs.get(0).objectKey()).isEqualTo("tickets/CODE1.png");
    }

    @Test
    void bookingDomainShapeWithTicketCodesIsSupported() throws Exception {
        var refs = TicketRef.fromMessage(json("{\"ticketCodes\":[\"AAA\",\"BBB\",\"AAA\"]}"));

        assertThat(refs).extracting(TicketRef::objectKey).containsExactly("tickets/AAA.png", "tickets/BBB.png");
    }

    @Test
    void ticketIdIsTheLastResort() throws Exception {
        UUID id = UUID.randomUUID();
        var refs = TicketRef.fromMessage(json("{\"tickets\":[{\"ticketId\":\"" + id + "\"}]}"));

        assertThat(refs).containsExactly(TicketRef.ofCode(id.toString()));
    }

    @Test
    void dangerousOrEmptyInputIsRejected() {
        assertThatThrownBy(() -> TicketRef.fromMessage(json("{}"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TicketRef.fromMessage(json("{\"ticketCodes\":[\"../../etc/passwd\"]}")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TicketRef.fromMessage(json("{\"tickets\":[{\"qrObjectKey\":\"other/x.png\",\"code\":\"x\"}]}")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TicketRef.fromMessage(json("{\"tickets\":[{}]}")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}