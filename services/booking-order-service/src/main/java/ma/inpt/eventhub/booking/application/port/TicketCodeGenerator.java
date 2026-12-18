package ma.inpt.eventhub.booking.application.port;

/** Generates unique, human-shareable ticket codes. */
public interface TicketCodeGenerator {

    String generate();
}
