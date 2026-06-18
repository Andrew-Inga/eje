package com.example.dogmessenger

// Protocolo de texto comun, igual que Protocol.java del servidor.
// Una linea es un mensaje, campos separados por | y termina en \n.
object Protocol {
    const val SEP = "|"

    const val REGISTER = "REGISTER"         // REGISTER|id|tipo  (tipo = mobile)
    const val MSG = "MSG"                   // MSG|from|to|texto
    const val GROUP_CREATE = "GROUP_CREATE" // GROUP_CREATE|gid|a,b,c
    const val GROUP_MSG = "GROUP_MSG"       // GROUP_MSG|from|gid|texto
    const val FILE_BEGIN = "FILE_BEGIN"     // FILE_BEGIN|from|to|nombre|bytes|tipo
    const val FILE_CHUNK = "FILE_CHUNK"     // FILE_CHUNK|transferId|seq|b64
    const val FILE_END = "FILE_END"         // FILE_END|transferId
    const val HISTORY_REQ = "HISTORY_REQ"   // HISTORY_REQ|token
    const val HISTORY_DATA = "HISTORY_DATA" // HISTORY_DATA|emisor|linea
    const val CLONE_QR = "CLONE_QR"         // CLONE_QR|emisor|token
    const val SALE = "SALE"                 // SALE|from|accion|datos
    const val ACK = "ACK"                   // ACK|texto

    fun parse(line: String, max: Int): List<String> {
        return line.trim().split(SEP, limit = max)
    }

    fun build(vararg fields: String): String {
        return fields.joinToString(SEP) + "\n"
    }
}
