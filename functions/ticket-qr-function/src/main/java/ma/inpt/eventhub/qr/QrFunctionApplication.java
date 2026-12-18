package ma.inpt.eventhub.qr;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Event-triggered, stateless QR code generator (see the module README). */
@SpringBootApplication
@ConfigurationPropertiesScan
public class QrFunctionApplication {

    public static void main(String[] args) {
        SpringApplication.run(QrFunctionApplication.class, args);
    }
}