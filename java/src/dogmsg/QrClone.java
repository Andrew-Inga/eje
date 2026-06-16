package dogmsg;

import com.google.zxing.*;
import com.google.zxing.client.j2se.*;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeWriter;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Map;

// Genera y lee el QR para clonar un chat. ZXing solo codifica/decodifica
// imagenes, no comunica nada por red, asi que no rompe la regla de la PC4.
// El QR lleva el texto: host:puerto:token:id
public final class QrClone {

    private QrClone() {}

    public static void generar(String contenido, String rutaPng) throws Exception {
        QRCodeWriter writer = new QRCodeWriter();
        var matrix = writer.encode(contenido, BarcodeFormat.QR_CODE, 300, 300);
        MatrixToImageWriter.writeToPath(matrix, "PNG", new File(rutaPng).toPath());
        System.out.println("[qr] generado en " + rutaPng + "  ->  " + contenido);
    }

    public static String leer(String rutaPng) throws Exception {
        BufferedImage img = ImageIO.read(new File(rutaPng));
        var source = new BufferedImageLuminanceSource(img);
        var bitmap = new BinaryBitmap(new HybridBinarizer(source));
        Result res = new MultiFormatReader().decode(bitmap, Map.of(DecodeHintType.PURE_BARCODE, true));
        System.out.println("[qr] leido de " + rutaPng + "  ->  " + res.getText());
        return res.getText();
    }
}
