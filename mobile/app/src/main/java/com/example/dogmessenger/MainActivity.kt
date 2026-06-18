package com.example.dogmessenger

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import kotlin.concurrent.thread

// Pantalla de conexion: host, puerto (default 8899), id y clave. Al conectar se
// registra como tipo mobile y se pasa a la pantalla de chat.
class MainActivity : AppCompatActivity() {

    private lateinit var txtHost: EditText
    private lateinit var txtPuerto: EditText
    private lateinit var txtId: EditText
    private lateinit var txtClave: EditText
    private lateinit var btnConectar: Button
    private lateinit var txtEstado: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        txtHost = findViewById(R.id.txtHost)
        txtPuerto = findViewById(R.id.txtPuerto)
        txtId = findViewById(R.id.txtId)
        txtClave = findViewById(R.id.txtClave)
        btnConectar = findViewById(R.id.btnConectar)
        txtEstado = findViewById(R.id.txtEstado)

        btnConectar.setOnClickListener { conectar() }
    }

    private fun conectar() {
        val host = txtHost.text.toString().trim()
        val puertoStr = txtPuerto.text.toString().trim()
        val id = txtId.text.toString().trim()
        val clave = txtClave.text.toString().trim()

        if (host.isEmpty() || puertoStr.isEmpty() || id.isEmpty()) {
            Toast.makeText(this, "Completa host, puerto e id", Toast.LENGTH_SHORT).show()
            return
        }
        val puerto = puertoStr.toIntOrNull()
        if (puerto == null) {
            Toast.makeText(this, "Puerto invalido", Toast.LENGTH_SHORT).show()
            return
        }

        btnConectar.isEnabled = false
        txtEstado.text = "Conectando a $host:$puerto ..."

        // La conexion de socket NUNCA va en el hilo principal de Android.
        thread {
            try {
                ChatClient.conectar(host, puerto, id, clave)
                runOnUiThread {
                    txtEstado.text = "Conectado como $id"
                    val i = Intent(this, ChatActivity::class.java)
                    startActivity(i)
                    btnConectar.isEnabled = true
                }
            } catch (e: Exception) {
                runOnUiThread {
                    txtEstado.text = "No se pudo conectar: ${e.message}"
                    btnConectar.isEnabled = true
                }
            }
        }
    }
}
