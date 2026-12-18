package ma.inpt.eventhub.qr.qr;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** @param sizePx width and height of the PNG; @param marginModules quiet zone around the code, in QR modules */
@ConfigurationProperties("eventhub.qr")
public record QrProperties(int sizePx, int marginModules) {

    public QrProperties {
        if (sizePx < 64) {
            sizePx = 300;
        }
        if (marginModules < 0) {
            marginModules = 2;
        }
    }
}