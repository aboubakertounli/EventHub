package ma.inpt.eventhub.catalog.application;

import ma.inpt.eventhub.catalog.domain.TicketType;

import java.util.List;

/** Input description of a ticket type; the catalog only sells in MAD. */
public record TicketTypeDraft(String name, long priceCents, int capacity) {

    public TicketType toTicketType() {
        return TicketType.create(name, priceCents, capacity);
    }

    public static List<TicketType> toTicketTypes(List<TicketTypeDraft> drafts) {
        return drafts == null ? null : drafts.stream().map(TicketTypeDraft::toTicketType).toList();
    }
}