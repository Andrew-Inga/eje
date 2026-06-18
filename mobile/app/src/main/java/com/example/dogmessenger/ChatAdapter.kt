package com.example.dogmessenger

import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

// Un mensaje en la lista. mio = true se pinta a la derecha en verde, los recibidos
// a la izquierda en blanco. info = true es un aviso del sistema (centrado, gris).
data class Mensaje(val quien: String, val texto: String, val mio: Boolean, val info: Boolean = false)

// Adaptador de burbujas estilo chat para el RecyclerView.
class ChatAdapter(private val items: MutableList<Mensaje>) :
    RecyclerView.Adapter<ChatAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val contenedor: FrameLayout = v.findViewById(R.id.contenedorBurbuja)
        val burbuja: View = v.findViewById(R.id.burbuja)
        val quien: TextView = v.findViewById(R.id.txtQuien)
        val texto: TextView = v.findViewById(R.id.txtTexto)
        val aviso: TextView = v.findViewById(R.id.txtAviso)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_mensaje, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val m = items[position]
        if (m.info) {
            // aviso del sistema centrado, se oculta la burbuja
            holder.burbuja.visibility = View.GONE
            holder.aviso.visibility = View.VISIBLE
            holder.aviso.text = m.texto
            return
        }
        holder.aviso.visibility = View.GONE
        holder.burbuja.visibility = View.VISIBLE
        holder.quien.text = m.quien
        holder.texto.text = m.texto

        val params = holder.contenedor.layoutParams as ViewGroup.LayoutParams
        holder.contenedor.layoutParams = params

        // alinear la burbuja a un lado y darle color
        val lp = holder.burbuja.layoutParams as FrameLayout.LayoutParams
        if (m.mio) {
            lp.gravity = Gravity.END
            holder.burbuja.setBackgroundResource(R.drawable.bg_burbuja_yo)
        } else {
            lp.gravity = Gravity.START
            holder.burbuja.setBackgroundResource(R.drawable.bg_burbuja_otro)
        }
        holder.burbuja.layoutParams = lp
    }

    override fun getItemCount(): Int = items.size
}
