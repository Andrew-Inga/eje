package com.example.dogmessenger

import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets

// Cliente de socket nativo con un hilo lector. Singleton para que la conexion
// siga viva al cambiar de Activity.
object ChatClient {

    interface Listener {
        fun onLine(line: String)
        fun onInfo(texto: String)
        fun onDisconnected()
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

    // Abre el socket, registra como mobile y lanza el hilo lector. Fuera del hilo principal.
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
        } finally {
            listener?.onDisconnected()
        }
    }

    // Sincronizado por si varios hilos escriben a la vez.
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
