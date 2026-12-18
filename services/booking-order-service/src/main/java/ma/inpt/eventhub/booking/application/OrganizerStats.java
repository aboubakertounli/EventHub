package ma.inpt.eventhub.booking.application;

import java.util.List;

import ma.inpt.eventhub.booking.application.port.DashboardRow;

/** Aggregated organizer statistics for an event. */
public record OrganizerStats(
        String catalogEventId,
        int totalCapacity,
        int totalHeld,
        int totalSold,
        long totalRevenueCents,
        List<DashboardRow> ticketTypes) {
}
