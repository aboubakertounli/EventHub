package ma.inpt.eventhub.qr.qr;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * A ticket to render: the {@code code} encoded in the QR image and the {@code objectKey} it is stored under
 * ({@code tickets/{code}.png}).
 *
 * <p>Both values end up in an object key, so they are strictly validated.
 */
public record TicketRef(String code, String objectKey) {

    public static final String KEY_PREFIX = "tickets/";
    private static final String CODE_CHARS = "[A-Za-z0-9][A-Za-z0-9._-]{0,127}";
    private static final Pattern CODE = Pattern.compile(CODE_CHARS);
    private static final Pattern KEY = Pattern.compile("tickets/(" + CODE_CHARS + ")\\.png");

    public TicketRef {
        if (code == null || !CODE.matcher(code).matches()) {
            throw new IllegalArgumentException("Invalid ticket code: " + code);
        }
        if (objectKey == null || !KEY.matcher(objectKey).matches()) {
            throw new IllegalArgumentException("Invalid QR object key: " + objectKey);
        }
    }

    public static TicketRef ofCode(String code) {
        return new TicketRef(code, KEY_PREFIX + code + ".png");
    }

    /**
     * Extracts the tickets of a {@code TicketsIssued} message. Accepts the contract shape
     * ({@code tickets: [{ticketId, ticketTypeId, qrObjectKey}]}, optionally with an explicit {@code code}) and the
     * booking domain shape ({@code ticketCodes: ["..."]}).
     *
     * @throws IllegalArgumentException if the message carries no valid ticket
     */
    public static List<TicketRef> fromMessage(JsonNode body) {
        Map<String, TicketRef> byKey = new LinkedHashMap<>();
        JsonNode tickets = body.get("tickets");
        if (tickets != null && tickets.isArray()) {
            for (JsonNode ticket : tickets) {
                TicketRef ref = fromTicket(ticket);
                byKey.putIfAbsent(ref.objectKey(), ref);
            }
        }
        JsonNode codes = body.get("ticketCodes");
        if (codes != null && codes.isArray()) {
            for (JsonNode code : codes) {
                TicketRef ref = ofCode(code.asText());
                byKey.putIfAbsent(ref.objectKey(), ref);
            }
        }
        if (byKey.isEmpty()) {
            throw new IllegalArgumentException("TicketsIssued without tickets");
        }
        return new ArrayList<>(byKey.values());
    }

    private static TicketRef fromTicket(JsonNode ticket) {
        if (ticket.isTextual()) {
            return ofCode(ticket.asText());
        }
        String key = text(ticket, "qrObjectKey");
        String code = text(ticket, "code");
        if (code == null) {
            code = text(ticket, "ticketCode");
        }
        if (code == null && key != null) {
            var matcher = KEY.matcher(key);
            if (matcher.matches()) {
                code = matcher.group(1);
            }
        }
        if (code == null) {
            code = text(ticket, "ticketId");
        }
        return key == null ? ofCode(code) : new TicketRef(code, key);
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() || value.asText().isBlank() ? null : value.asText();
    }
}