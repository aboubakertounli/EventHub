package ma.inpt.eventhub.booking;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

import ma.inpt.eventhub.booking.infrastructure.config.BookingProperties;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(BookingProperties.class)
public class BookingApplication {

    public static void main(String[] args) {
        SpringApplication.run(BookingApplication.class, args);
    }
}
