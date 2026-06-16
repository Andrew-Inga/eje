package dogmsg;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import java.security.MessageDigest;
import java.util.Base64;
import java.nio.charset.StandardCharsets;

// Cifrado punto a punto. El texto se cifra en el cliente antes de enviarlo y se
// descifra en el cliente que recibe. El servidor solo enruta el texto cifrado,
// nunca ve el contenido. Usa AES con una clave compartida por la conversacion.
public final class Crypto {

    private Crypto() {}

    private static SecretKeySpec clave(String clave) throws Exception {
        // deriva 16 bytes desde la clave compartida con SHA-256
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(clave.getBytes(StandardCharsets.UTF_8));
        byte[] key16 = new byte[16];
        System.arraycopy(hash, 0, key16, 0, 16);
        return new SecretKeySpec(key16, "AES");
    }

    public static String cifrar(String texto, String clave) throws Exception {
        Cipher c = Cipher.getInstance("AES");
        c.init(Cipher.ENCRYPT_MODE, clave(clave));
        return Base64.getEncoder().encodeToString(c.doFinal(texto.getBytes(StandardCharsets.UTF_8)));
    }

    public static String descifrar(String b64, String clave) throws Exception {
        Cipher c = Cipher.getInstance("AES");
        c.init(Cipher.DECRYPT_MODE, clave(clave));
        byte[] datos = c.doFinal(Base64.getDecoder().decode(b64));
        return new String(datos, StandardCharsets.UTF_8);
    }
}
