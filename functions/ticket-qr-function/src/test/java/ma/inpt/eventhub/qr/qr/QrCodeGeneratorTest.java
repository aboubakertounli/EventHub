package ma.inpt.eventhub.qr.qr;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;

class QrCodeGeneratorTest {

    private final QrCodeGenerator generator = new QrCodeGenerator(new QrProperties(300, 2));

    @Test
    void producesAPngThatDecodesBackToTheTicketCode() throws Exception {
        byte[] png = generator.png("EVT-7F3A9C21");

        assertThat(png).startsWith(0x89, 'P', 'N', 'G');
        var image = ImageIO.read(new ByteArrayInputStream(png));
        assertThat(image.getWidth()).isEqualTo(300);
        assertThat(image.getHeight()).isEqualTo(300);
        var decoded = new MultiFormatReader().decode(
                new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(image))));
        assertThat(decoded.getText()).isEqualTo("EVT-7F3A9C21");
    }

    @Test
    void outputIsDeterministicSoReprocessingRewritesTheSameObject() {
        assertThat(generator.png("ABC123")).isEqualTo(generator.png("ABC123"));
        assertThat(generator.png("ABC123")).isNotEqualTo(generator.png("ABC124"));
    }
}