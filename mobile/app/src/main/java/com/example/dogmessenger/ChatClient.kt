package com.example.dogmessenger

import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets

// Cliente de socket nativo (java.net.Socket). Mantiene un hilo de lectura que
// recibe linea por linea del servidor y avisa a quien escuche. Toda la red corre
// fuera del hilo principal de Android. Se expone como objeto unico (singleton)
// para que la conexion siga viva al pasar de una Activity a otra.
object ChatClient {

    // Quien escucha los eventos del cliente (la Activity de chat).
    interface Listener {
        fun onLine(line: String)        // linea cruda recibida del servidor
        fun onInfo(texto: String)       // aviso interno (conectado, error, etc.)
        fun onDisconnected()            // se cerro la conexion
    }

    private var socket: Socket? = null
    private var out: BufferedWriter? = null
    private var input: BufferedReader? = null
    private var lector: Thread? = null

    @Volatile
    var listener: Listener? = null

    var myId: String = ""
        private set
    var clave: String? = null
        private set
    var host: String = ""
        private set
    var puerto: Int = 0
        private set

    val conectado: Boolean
        get() = socket?.isConnected == true && socket?.isClosed == false

    // Abre el socket, registra como tipo mobile y lanza el hilo lector.
    // Debe llamarse fuera del hilo principal (lanza excepcion si falla).
    fun conectar(host: String, puerto: Int, id: String, clave: String?) {
        cerrar()
        val s = Socket()
        s.connect(InetSocketAddress(host, puerto), 8000)
        socket = s
        out = BufferedWriter(OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8))
        input = BufferedReader(InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8))
        this.myId = id
        this.host = host
        this.puerto = puerto
        this.clave = if (clave.isNullOrBlank()) null else clave

        // REGISTER|id|mobile  -> clave del enunciado: el movil se anuncia como mobile
        enviarLinea(Protocol.build(Protocol.REGISTER, id, "mobile"))

        lector = Thread { escuchar() }.also { it.isDaemon = true; it.start() }
    }

    private fun escuchar() {
        try {
            val br = input ?: return
            var line: String?
            while (br.readLine().also { line = it } != null) {
                val l = line ?: continue
                listener?.onLine(l)
            }
        } catch (e: Exception) {
            // socket cerrado o error de lectura
        } finally {
            listener?.onDisconnected()
        }
    }

    // Escribe una linea cruda en el socket. Sincronizado por si varios hilos
    // (envio, archivos) escriben a la vez.
    @Synchronized
    fun enviarLinea(linea: String) {
        val w = out ?: throw IllegalStateException("no conectado")
        w.write(linea)
        w.flush()
    }

    fun cerrar() {
        try { socket?.close() } catch (e: Exception) {}
        socket = null
        out = null
        input = null
        lector = null
    }
}
