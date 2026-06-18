package com.example.dogmessenger

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

// Genera imagenes QR con ZXing. ZXing solo codifica y decodifica imagenes, no
// comunica por red, por eso esta permitido por el enunciado. El contenido del QR
// es host:puerto:token, igual que el del cliente desktop.
object QrUtil {

    // Crea un Bitmap en blanco y negro con el contenido dado.
    fun generar(contenido: String, lado: Int = 600): Bitmap {
        val matriz = QRCodeWriter().encode(contenido, BarcodeFormat.QR_CODE, lado, lado)
        val ancho = matriz.width
        val alto = matriz.height
        val bmp = Bitmap.createBitmap(ancho, alto, Bitmap.Config.RGB_565)
        for (x in 0 until ancho) {
            for (y in 0 until alto) {
                bmp.setPixel(x, y, if (matriz.get(x, y)) Color.BLACK else Color.WHITE)
            }
        }
        return bmp
    }
}
