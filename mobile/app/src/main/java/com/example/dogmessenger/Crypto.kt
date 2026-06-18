package com.example.dogmessenger

import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

// Cifrado punto a punto. El texto se cifra en el cliente antes de enviarlo y se
// descifra en el cliente que recibe. El servidor solo enruta el texto cifrado.
// Replica exactamente java/src/dogmsg/Crypto.java: deriva 16 bytes de la clave
// compartida con SHA-256, cifra con AES (ECB por defecto en Java) y codifica en
// Base64. Asi movil y desktop se entienden con la misma clave.
object Crypto {

    private fun clave(clave: String): SecretKeySpec {
        // deriva 16 bytes desde la clave compartida con SHA-256
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(clave.toByteArray(StandardCharsets.UTF_8))
        val key16 = ByteArray(16)
        System.arraycopy(hash, 0, key16, 0, 16)
        return SecretKeySpec(key16, "AES")
    }

    fun cifrar(texto: String, clave: String): String {
        val c = Cipher.getInstance("AES")
        c.init(Cipher.ENCRYPT_MODE, clave(clave))
        val cifrado = c.doFinal(texto.toByteArray(StandardCharsets.UTF_8))
        // NO_WRAP para que el Base64 sea de una sola linea igual que el de Java
        return Base64.encodeToString(cifrado, Base64.NO_WRAP)
    }

    fun descifrar(b64: String, clave: String): String {
        val c = Cipher.getInstance("AES")
        c.init(Cipher.DECRYPT_MODE, clave(clave))
        val datos = c.doFinal(Base64.decode(b64, Base64.NO_WRAP))
        return String(datos, StandardCharsets.UTF_8)
    }
}
