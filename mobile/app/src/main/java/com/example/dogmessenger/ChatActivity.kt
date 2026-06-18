package com.example.dogmessenger

import android.app.AlertDialog
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlin.concurrent.thread

// Pantalla de chat: lista de burbujas, campo destino, campo texto y botones de
// enviar, grupo, ventas, mi QR y escanear QR. Implementa el Listener del cliente
// para recibir las lineas del servidor en el hilo lector y pintarlas en la UI.
class ChatActivity : AppCompatActivity(), ChatClient.Listener {

    private lateinit var recycler: RecyclerView
    private lateinit var adapter: ChatAdapter
    private val mensajes = mutableListOf<Mensaje>()

    private lateinit var txtDestino: EditText
    private lateinit var txtMensaje: EditText

    // Lanzador del escaneo de QR con la camara (zxing-android-embedded).
    private val scanLauncher = registerForActivityResult(ScanContract()) { resultado ->
        if (resultado.contents != null) {
            procesarQrEscaneado(resultado.contents)
        } else {
            info("Escaneo cancelado")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat)

        recycler = findViewById(R.id.recyclerMensajes)
        adapter = ChatAdapter(mensajes)
        recycler.layoutManager = LinearLayoutManager(this).apply { stackFromEnd = true }
        recycler.adapter = adapter

        txtDestino = findViewById(R.id.txtDestino)
        txtMensaje = findViewById(R.id.txtMensaje)

        findViewById<TextView>(R.id.txtTitulo).text = "Dog Messenger - ${ChatClient.myId}"

        findViewById<Button>(R.id.btnEnviar).setOnClickListener { enviar() }
        findViewById<Button>(R.id.btnGrupo).setOnClickListener { dialogoGrupo() }
        findViewById<Button>(R.id.btnVentas).setOnClickListener { dialogoVentas() }
        findViewById<Button>(R.id.btnMiQr).setOnClickListener { pedirQr() }
        findViewById<Button>(R.id.btnEscanear).setOnClickListener { escanearQr() }

        ChatClient.listener = this
        info("Conectado como ${ChatClient.myId}")
    }

    override fun onDestroy() {
        super.onDestroy()
        if (ChatClient.listener === this) ChatClient.listener = null
    }

    // ---- Envio de mensajes 1 a 1 ----

    private fun enviar() {
        val texto = txtMensaje.text.toString().trim()
        if (texto.isEmpty()) return
        val to = txtDestino.text.toString().trim()
        if (to.isEmpty()) {
            Toast.makeText(this, "Escribe a quien en el campo destino", Toast.LENGTH_SHORT).show()
            return
        }
        thread {
            try {
                val clave = ChatClient.clave
                val payload = if (clave != null) Crypto.cifrar(texto, clave) else texto
                ChatClient.enviarLinea(Protocol.build(Protocol.MSG, ChatClient.myId, to, payload))
                runOnUiThread {
                    agregar(Mensaje("yo -> $to", texto, true))
                    txtMensaje.setText("")
                }
            } catch (e: Exception) {
                runOnUiThread { info("Error al enviar: ${e.message}") }
            }
        }
    }

    // ---- Grupos ----

    private fun dialogoGrupo() {
        val cont = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 0)
        }
        val gid = EditText(this).apply { hint = "Nombre del grupo" }
        val miembros = EditText(this).apply { hint = "Miembros (ids separados por coma)" }
        val texto = EditText(this).apply { hint = "Mensaje al grupo (opcional)" }
        cont.addView(gid); cont.addView(miembros); cont.addView(texto)

        AlertDialog.Builder(this)
            .setTitle("Grupo - ${ChatClient.myId}")
            .setView(cont)
            .setPositiveButton("Crear / Enviar") { _, _ ->
                val g = gid.text.toString().trim()
                val m = miembros.text.toString().trim()
                val t = texto.text.toString().trim()
                if (g.isEmpty() || m.isEmpty()) {
                    info("Falta nombre o miembros del grupo")
                    return@setPositiveButton
                }
                enviarGrupo(g, m, t)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun enviarGrupo(gid: String, miembros: String, texto: String) {
        thread {
            try {
                ChatClient.enviarLinea(Protocol.build(Protocol.GROUP_CREATE, gid, miembros))
                runOnUiThread { info("Grupo creado: $gid ($miembros)") }
                if (texto.isNotEmpty()) {
                    val clave = ChatClient.clave
                    val payload = if (clave != null) Crypto.cifrar(texto, clave) else texto
                    ChatClient.enviarLinea(Protocol.build(Protocol.GROUP_MSG, ChatClient.myId, gid, payload))
                    runOnUiThread { agregar(Mensaje("yo -> grupo $gid", texto, true)) }
                }
            } catch (e: Exception) {
                runOnUiThread { info("Error en grupo: ${e.message}") }
            }
        }
    }

    // ---- Ventas ----

    private fun dialogoVentas() {
        val acciones = arrayOf("REGISTRAR_CLIENTE", "COMPRAR", "SEGUIMIENTO", "REPORTE")
        val cont = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 0)
        }
        val spinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@ChatActivity,
                android.R.layout.simple_spinner_dropdown_item, acciones)
        }
        val dato = EditText(this).apply { hint = "Dato (correo, producto o comprobante)" }
        cont.addView(spinner); cont.addView(dato)

        AlertDialog.Builder(this)
            .setTitle("Ventas - ${ChatClient.myId}")
            .setView(cont)
            .setPositiveButton("Enviar") { _, _ ->
                val acc = spinner.selectedItem.toString()
                var d = dato.text.toString().trim()
                if (d.isEmpty()) d = "-"
                enviarVenta(acc, d)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun enviarVenta(accion: String, dato: String) {
        thread {
            try {
                ChatClient.enviarLinea(Protocol.build(Protocol.SALE, ChatClient.myId, accion, dato))
                runOnUiThread { info("Venta enviada: $accion $dato") }
            } catch (e: Exception) {
                runOnUiThread { info("Error en ventas: ${e.message}") }
            }
        }
    }

    // ---- QR: pedir token (Mi QR) ----

    private fun pedirQr() {
        thread {
            try {
                // CLONE_QR|miId|REQUEST -> el servidor responde con el token
                ChatClient.enviarLinea(Protocol.build(Protocol.CLONE_QR, ChatClient.myId, "REQUEST"))
                runOnUiThread { info("Generando QR para clonar este chat...") }
            } catch (e: Exception) {
                runOnUiThread { info("Error al pedir QR: ${e.message}") }
            }
        }
    }

    // Muestra el QR con host:puerto:token en un dialogo.
    private fun mostrarMiQr(token: String) {
        val contenido = "${ChatClient.host}:${ChatClient.puerto}:$token"
        try {
            val bmp = QrUtil.generar(contenido)
            val img = ImageView(this).apply {
                setImageBitmap(bmp)
                setPadding(20, 20, 20, 20)
            }
            AlertDialog.Builder(this)
                .setTitle("Escanea para clonar el chat de ${ChatClient.myId}")
                .setMessage(contenido)
                .setView(img)
                .setPositiveButton("Cerrar", null)
                .show()
        } catch (e: Exception) {
            info("Error al generar QR: ${e.message}")
        }
    }

    // ---- QR: escanear con la camara (Escanear QR) ----

    private fun escanearQr() {
        val opciones = ScanOptions().apply {
            setPrompt("Apunta al QR del otro equipo")
            setBeepEnabled(false)
            setOrientationLocked(false)
            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
        }
        scanLauncher.launch(opciones)
    }

    // El QR escaneado trae host:puerto:token. Se toma el token y se pide el
    // historial para clonar el chat del emisor (lo mas importante del movil).
    private fun procesarQrEscaneado(contenido: String) {
        val partes = contenido.split(":")
        if (partes.size < 3) {
            info("QR no valido: $contenido")
            return
        }
        val token = partes[2]
        thread {
            try {
                ChatClient.enviarLinea(Protocol.build(Protocol.HISTORY_REQ, token))
                runOnUiThread { info("Clonando chat con token $token ...") }
            } catch (e: Exception) {
                runOnUiThread { info("Error al clonar: ${e.message}") }
            }
        }
    }

    // ---- Listener del cliente: lineas crudas del servidor ----

    override fun onLine(line: String) {
        runOnUiThread { manejarLinea(line) }
    }

    override fun onInfo(texto: String) {
        runOnUiThread { info(texto) }
    }

    override fun onDisconnected() {
        runOnUiThread { info("Conexion cerrada") }
    }

    private fun manejarLinea(line: String) {
        when {
            line.startsWith(Protocol.MSG + "|") -> {
                val f = Protocol.parse(line, 4)
                var texto = if (f.size > 3) f[3] else ""
                texto = descifrarSiHay(texto)
                val de = if (f.size > 1) f[1] else "?"
                agregar(Mensaje(de, texto, false))
            }
            line.startsWith(Protocol.GROUP_MSG + "|") -> {
                val f = Protocol.parse(line, 4)
                var texto = if (f.size > 3) f[3] else ""
                texto = descifrarSiHay(texto)
                val de = if (f.size > 1) f[1] else "?"
                val g = if (f.size > 2) f[2] else "?"
                agregar(Mensaje("$de (grupo $g)", texto, false))
            }
            line.startsWith(Protocol.CLONE_QR + "|") -> {
                val f = Protocol.parse(line, 3)
                if (f.size >= 3) mostrarMiQr(f[2])
            }
            line.startsWith(Protocol.HISTORY_DATA + "|") -> {
                // HISTORY_DATA|emisor|MSG|from|to|payload
                val f = Protocol.parse(line, 3)
                val interno = if (f.size >= 3) f[2] else line
                var quien = "clon"
                var texto = interno
                if (interno.startsWith(Protocol.MSG + "|")) {
                    val m = Protocol.parse(interno, 4)
                    if (m.size >= 4) {
                        quien = "${m[1]} -> ${m[2]}"
                        texto = descifrarSiHay(m[3])
                    }
                }
                agregar(Mensaje(quien, texto, false))
            }
            line.startsWith(Protocol.ACK + "|METRICAS|") -> {
                val f = Protocol.parse(line, 3)
                val rep = if (f.size >= 3) f[2] else ""
                agregar(Mensaje("VentasBot", "Reporte: $rep", false))
            }
            line.startsWith(Protocol.ACK + "|") -> {
                val f = Protocol.parse(line, 2)
                info(if (f.size > 1) f[1] else line)
            }
            else -> info(line)
        }
    }

    private fun descifrarSiHay(texto: String): String {
        val clave = ChatClient.clave ?: return texto
        return try { Crypto.descifrar(texto, clave) } catch (e: Exception) { texto }
    }

    // ---- Utiles de UI ----

    private fun agregar(m: Mensaje) {
        mensajes.add(m)
        adapter.notifyItemInserted(mensajes.size - 1)
        recycler.scrollToPosition(mensajes.size - 1)
    }

    private fun info(texto: String) {
        agregar(Mensaje("", texto, mio = false, info = true))
    }
}
