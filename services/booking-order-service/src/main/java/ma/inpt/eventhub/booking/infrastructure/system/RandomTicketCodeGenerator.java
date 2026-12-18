package ma.inpt.eventhub.booking.infrastructure.system;

import java.security.SecureRandom;

import org.springframework.stereotype.Component;

import ma.inpt.eventhub.booking.application.port.TicketCodeGenerator;

/** Generates short, unambiguous, uppercase ticket codes (e.g. {@code TKT-7F3K-9QD2}). */
@Component
public class RandomTicketCodeGenerator implements TicketCodeGenerator {

    private static final char[] ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    @Override
    public String generate() {
        return "TKT-" + block() + "-" + block();
    }

    private static String block() {
        StringBuilder sb = new StringBuilder(4);
        for (int i = 0; i < 4; i++) {
            sb.append(ALPHABET[RANDOM.nextInt(ALPHABET.length)]);
        }
        return sb.toString();
    }
}
