package dogmsg;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

// Cliente desktop con la apariencia del Dog Messenger del enunciado:
// cabecera azul con el logo del perrito, burbujas de chat y barra de envio.
// Reusa el mismo protocolo, cifrado y clonado por QR del cliente de consola.
//   java -cp "out:lib/*" dogmsg.ChatDesktop
public class ChatDesktop extends JFrame {

    static final Color AZUL = new Color(33, 122, 211);
    static final Color FONDO = new Color(236, 229, 221);
    static final Color BURBUJA_YO = new Color(220, 248, 198);
    static final Color BURBUJA_OTRO = Color.WHITE;
    static final Color VERDE = new Color(37, 211, 102);

    private final JPanel mensajes = new JPanel();
    private final JScrollPane scroll;
    private final JTextField destino = new JTextField(6);
    private final JTextField mensaje = new JTextField(18);
    private final JTextField clave = new JTextField(6);
    private BufferedImage logo;

    private BufferedWriter out;
    private BufferedReader in;
    private String myId;
    private String claveActual;
    private String hostActual;
    private int puertoActual;

    public ChatDesktop() {
        super("Dog Messenger");
        setSize(400, 640);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLayout(new BorderLayout());
        try { logo = ImageIO.read(new File("assets/dog.png")); } catch (IOException ignored) {}

        add(cabecera(), BorderLayout.NORTH);

        mensajes.setLayout(new BoxLayout(mensajes, BoxLayout.Y_AXIS));
        mensajes.setBackground(FONDO);
        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setBackground(FONDO);
        wrap.add(mensajes, BorderLayout.NORTH);
        scroll = new JScrollPane(wrap);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        add(scroll, BorderLayout.CENTER);

        add(barraEnvio(), BorderLayout.SOUTH);
    }

    private JComponent cabecera() {
        JPanel barra = new JPanel(new BorderLayout());
        barra.setBackground(AZUL);
        barra.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));

        JLabel icono = new JLabel();
        if (logo != null) {
            Image mini = logo.getScaledInstance(40, 40, Image.SCALE_SMOOTH);
            icono.setIcon(new ImageIcon(mini));
        }
        JLabel titulo = new JLabel("  Dog Messenger");
        titulo.setForeground(Color.WHITE);
        titulo.setFont(new Font("SansSerif", Font.BOLD, 18));

        JPanel izq = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        izq.setOpaque(false);
        izq.add(icono);
        izq.add(titulo);
        barra.add(izq, BorderLayout.WEST);

        // panel de conexion debajo de la barra azul
        JPanel conn = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4));
        conn.setBackground(AZUL.darker());
        JTextField host = new JTextField("127.0.0.1", 8);
        JTextField puerto = new JTextField("8899", 4);
        JTextField id = new JTextField("yo", 5);
        JButton conectar = new JButton("Conectar");
        for (JComponent c : new JComponent[]{lbl("host"), host, lbl("puerto"), puerto, lbl("id"), id, lbl("clave"), clave})
            conn.add(c);
        conn.add(conectar);
        conectar.addActionListener(e ->
            conectar(host.getText().trim(), Integer.parseInt(puerto.getText().trim()), id.getText().trim()));

        JPanel norte = new JPanel(new BorderLayout());
        norte.add(barra, BorderLayout.NORTH);
        norte.add(conn, BorderLayout.SOUTH);
        return norte;
    }

    private JLabel lbl(String t) {
        JLabel l = new JLabel(t);
        l.setForeground(Color.WHITE);
        return l;
    }

    private JPanel barraEnvio() {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 6));
        p.setBackground(FONDO);
        JButton enviar = new JButton("Enviar");
        // en macOS el color de fondo solo se ve si el boton es opaco y sin borde pintado
        enviar.setOpaque(true);
        enviar.setBorderPainted(false);
        enviar.setBackground(VERDE);
        enviar.setForeground(Color.WHITE);
        JButton qr = new JButton("Mi QR");
        JButton leer = new JButton("Leer QR");
        JButton ventas = new JButton("Ventas");
        JButton archivo = new JButton("Archivo");
        JButton grupo = new JButton("Grupo");
        p.add(lblOscuro("para")); p.add(destino);
        p.add(mensaje); p.add(enviar); p.add(qr); p.add(leer); p.add(ventas);
        p.add(archivo); p.add(grupo);
        enviar.addActionListener(e -> enviar());
        mensaje.addActionListener(e -> enviar());
        qr.addActionListener(e -> emitirQr());
        leer.addActionListener(e -> leerQr());
        ventas.addActionListener(e -> abrirVentas());
        archivo.addActionListener(e -> enviarArchivo());
        grupo.addActionListener(e -> abrirGrupo());
        return p;
    }

    // Parte un archivo en trozos base64 y lo manda al destinatario via el chat.
    private void enviarArchivo() {
        if (out == null) { aviso("primero conecta"); return; }
        String to = destino.getText().trim();
        if (to.isEmpty()) { aviso("escribe a quien en el campo para"); return; }
        JFileChooser fc = new JFileChooser();
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File f = fc.getSelectedFile();
        new Thread(() -> {
            try {
                String nombre = f.getName();
                long total = f.length();
                String tipo = nombre.toLowerCase().matches(".*\\.(png|jpg|jpeg|gif)") ? "img" : "file";
                String tid = myId + "-" + nombre;
                out.write(Protocol.build(Protocol.FILE_BEGIN, myId, to, nombre, String.valueOf(total), tipo));
                try (var in = new java.io.BufferedInputStream(new java.io.FileInputStream(f))) {
                    byte[] buf = new byte[1024];
                    int n, seq = 0;
                    while ((n = in.read(buf)) > 0) {
                        String b64 = java.util.Base64.getEncoder().encodeToString(java.util.Arrays.copyOf(buf, n));
                        out.write(Protocol.build(Protocol.FILE_CHUNK, tid, String.valueOf(seq), b64));
                        seq++;
                    }
                }
                out.write(Protocol.build(Protocol.FILE_END, tid));
                out.flush();
                SwingUtilities.invokeLater(() -> burbuja("yo -> " + to, "[envie archivo: " + nombre + "]", true));
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> aviso("error al enviar archivo: " + ex.getMessage()));
            }
        }).start();
    }

    // Crea un grupo y deja enviar un mensaje a todos sus miembros.
    private void abrirGrupo() {
        if (out == null) { aviso("primero conecta"); return; }
        JTextField gid = new JTextField(10);
        JTextField miembros = new JTextField(16);
        JTextField texto = new JTextField(16);
        JPanel form = new JPanel(new GridLayout(0, 1, 4, 4));
        form.add(new JLabel("Nombre del grupo:")); form.add(gid);
        form.add(new JLabel("Miembros (ids separados por coma):")); form.add(miembros);
        form.add(new JLabel("Mensaje al grupo (opcional):")); form.add(texto);
        int r = JOptionPane.showConfirmDialog(this, form, "Grupo - " + myId,
            JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (r != JOptionPane.OK_OPTION) return;
        try {
            String g = gid.getText().trim();
            String m = miembros.getText().trim();
            if (g.isEmpty() || m.isEmpty()) { aviso("falta nombre o miembros"); return; }
            out.write(Protocol.build(Protocol.GROUP_CREATE, g, m));
            out.flush();
            aviso("grupo creado: " + g + " (" + m + ")");
            String t = texto.getText().trim();
            if (!t.isEmpty()) {
                String payload = claveActual != null ? Crypto.cifrar(t, claveActual) : t;
                out.write(Protocol.build(Protocol.GROUP_MSG, myId, g, payload));
                out.flush();
                burbuja("yo -> grupo " + g, t, true);
            }
        } catch (Exception ex) {
            aviso("error en grupo: " + ex.getMessage());
        }
    }

    // Mini formulario de ventas: arma el comando SALE y lo manda al nodo de ventas.
    // La respuesta del VentasBot llega al chat como un mensaje normal.
    private void abrirVentas() {
        if (out == null) { aviso("primero conecta"); return; }
        String[] acciones = {"REGISTRAR_CLIENTE", "COMPRAR", "SEGUIMIENTO", "REPORTE"};
        JComboBox<String> accion = new JComboBox<>(acciones);
        JTextField dato = new JTextField(16);

        JPanel form = new JPanel(new GridLayout(0, 1, 4, 4));
        form.add(new JLabel("Accion:"));
        form.add(accion);
        form.add(new JLabel("Dato (correo, producto o comprobante):"));
        form.add(dato);

        int r = JOptionPane.showConfirmDialog(this, form, "Ventas - " + myId,
            JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (r != JOptionPane.OK_OPTION) return;

        try {
            String acc = (String) accion.getSelectedItem();
            String d = dato.getText().trim();
            if (d.isEmpty()) d = "-";
            out.write(Protocol.build(Protocol.SALE, myId, acc, d));
            out.flush();
            aviso("venta enviada: " + acc + " " + d);
        } catch (IOException ex) {
            aviso("error en ventas: " + ex.getMessage());
        }
    }

    private JLabel lblOscuro(String t) {
        JLabel l = new JLabel(t);
        l.setForeground(Color.DARK_GRAY);
        return l;
    }

    // Burbuja de chat alineada a un lado (mio a la derecha, otro a la izquierda).
    private void burbuja(String quien, String texto, boolean mio) {
        String html = "<html><b>" + quien + "</b><br>" + texto.replace("<", "&lt;") + "</html>";
        JLabel b = new JLabel(html);
        b.setOpaque(true);
        b.setBackground(mio ? BURBUJA_YO : BURBUJA_OTRO);
        b.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));

        JPanel fila = new JPanel(new BorderLayout());
        fila.setOpaque(false);
        fila.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
        fila.add(b, mio ? BorderLayout.EAST : BorderLayout.WEST);
        fila.setMaximumSize(new Dimension(Integer.MAX_VALUE, b.getPreferredSize().height + 6));

        mensajes.add(fila);
        mensajes.revalidate();
        SwingUtilities.invokeLater(() ->
            scroll.getVerticalScrollBar().setValue(scroll.getVerticalScrollBar().getMaximum()));
    }

    private void aviso(String texto) {
        JLabel l = new JLabel(texto, SwingConstants.CENTER);
        l.setForeground(Color.GRAY);
        l.setAlignmentX(Component.CENTER_ALIGNMENT);
        mensajes.add(l);
        mensajes.revalidate();
    }

    private void conectar(String host, int port, String id) {
        try {
            Socket s = new Socket(host, port);
            out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));
            in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            myId = id;
            hostActual = host;
            puertoActual = port;
            claveActual = clave.getText().trim().isEmpty() ? null : clave.getText().trim();
            out.write(Protocol.build(Protocol.REGISTER, myId, "desktop"));
            out.flush();
            aviso("conectado como " + myId);
            new Thread(this::escuchar).start();
        } catch (IOException ex) {
            aviso("no se pudo conectar: " + ex.getMessage());
        }
    }

    private void escuchar() {
        try {
            String line;
            while ((line = in.readLine()) != null) {
                if (line.startsWith(Protocol.MSG + "|")) {
                    String[] f = Protocol.parse(line, 4);
                    String texto = f.length > 3 ? f[3] : "";
                    if (claveActual != null) {
                        try { texto = Crypto.descifrar(texto, claveActual); } catch (Exception ig) {}
                    }
                    final String t = texto, de = f[1];
                    SwingUtilities.invokeLater(() -> burbuja(de, t, false));
                } else if (line.startsWith(Protocol.GROUP_MSG + "|")) {
                    // GROUP_MSG|from|gid|payload
                    String[] f = Protocol.parse(line, 4);
                    String texto = f.length > 3 ? f[3] : "";
                    if (claveActual != null) {
                        try { texto = Crypto.descifrar(texto, claveActual); } catch (Exception ig) {}
                    }
                    final String t = texto, de = f[1], g = f[2];
                    SwingUtilities.invokeLater(() -> burbuja(de + " (grupo " + g + ")", t, false));
                } else if (line.startsWith(Protocol.CLONE_QR + "|")) {
                    // el servidor devolvio el token: generar y mostrar el QR
                    String[] f = Protocol.parse(line, 3);
                    if (f.length >= 3) {
                        final String token = f[2];
                        SwingUtilities.invokeLater(() -> mostrarQr(token));
                    }
                } else if (line.startsWith(Protocol.HISTORY_DATA + "|")) {
                    // HISTORY_DATA|emisor|MSG|from|to|payload  (payload cifrado si hay clave)
                    String[] f = Protocol.parse(line, 3);
                    String interno = f.length >= 3 ? f[2] : line;
                    String quien = "clon", texto = interno;
                    if (interno.startsWith(Protocol.MSG + "|")) {
                        String[] m = Protocol.parse(interno, 4);
                        if (m.length >= 4) {
                            quien = m[1] + " -> " + m[2];
                            texto = m[3];
                            if (claveActual != null) {
                                try { texto = Crypto.descifrar(texto, claveActual); } catch (Exception ig) {}
                            }
                        }
                    }
                    final String q = quien, t = texto;
                    SwingUtilities.invokeLater(() -> burbuja(q, t, false));
                } else if (line.startsWith(Protocol.ACK + "|METRICAS|")) {
                    // reporte de ventas: mostrarlo como burbuja del VentasBot
                    final String rep = Protocol.parse(line, 3)[2];
                    SwingUtilities.invokeLater(() -> burbuja("VentasBot", "Reporte: " + rep, false));
                } else if (line.startsWith(Protocol.ACK + "|")) {
                    final String l = Protocol.parse(line, 2).length > 1 ? Protocol.parse(line, 2)[1] : line;
                    SwingUtilities.invokeLater(() -> aviso(l));
                } else {
                    final String l = line;
                    SwingUtilities.invokeLater(() -> aviso(l));
                }
            }
        } catch (IOException ex) {
            SwingUtilities.invokeLater(() -> aviso("conexion cerrada"));
        }
    }

    private void enviar() {
        if (out == null) { aviso("primero conecta"); return; }
        String texto = mensaje.getText().trim();
        if (texto.isEmpty()) return;
        try {
            // si se escribe un comando crudo (SALE|, HISTORY_REQ|) se manda tal cual
            if (texto.startsWith(Protocol.SALE + "|") || texto.startsWith(Protocol.HISTORY_REQ + "|")) {
                out.write(texto + "\n");
                out.flush();
                aviso("enviado: " + texto);
                mensaje.setText("");
                return;
            }
            String to = destino.getText().trim();
            if (to.isEmpty()) { aviso("escribe a quien en el campo para"); return; }
            String payload = texto;
            if (claveActual != null) payload = Crypto.cifrar(texto, claveActual);
            out.write(Protocol.build(Protocol.MSG, myId, to, payload));
            out.flush();
            burbuja("yo -> " + to, texto, true);
            mensaje.setText("");
        } catch (Exception ex) {
            aviso("error al enviar: " + ex.getMessage());
        }
    }

    // Pide el token al servidor; cuando llega, escuchar() llama a mostrarQr().
    private void emitirQr() {
        if (out == null) { aviso("primero conecta"); return; }
        try {
            out.write(Protocol.build(Protocol.CLONE_QR, myId, "REQUEST"));
            out.flush();
            aviso("generando QR para clonar este chat...");
        } catch (IOException ex) {
            aviso("error al pedir QR: " + ex.getMessage());
        }
    }

    // Genera la imagen QR con host:puerto:token y la muestra en una ventana.
    private void mostrarQr(String token) {
        try {
            String contenido = hostActual + ":" + puertoActual + ":" + token;
            // guardar en la carpeta qr/ del proyecto, facil de encontrar
            File carpeta = new File("qr");
            carpeta.mkdirs();
            String ruta = new File(carpeta, "qr_" + myId + ".png").getAbsolutePath();
            QrClone.generar(contenido, ruta);
            BufferedImage img = ImageIO.read(new File(ruta));

            JDialog d = new JDialog(this, "Escanea para clonar el chat de " + myId, true);
            d.setLayout(new BorderLayout());
            d.add(new JLabel(new ImageIcon(img)), BorderLayout.CENTER);
            JLabel pie = new JLabel("<html>Guardado en: " + ruta +
                "<br>Desde otro equipo, abre este PNG con el boton Leer QR</html>", SwingConstants.CENTER);
            pie.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
            d.add(pie, BorderLayout.SOUTH);
            d.pack();
            d.setLocationRelativeTo(this);
            aviso("QR guardado en " + ruta);
            d.setVisible(true);
        } catch (Exception ex) {
            aviso("error al generar QR: " + ex.getMessage());
        }
    }

    // Lee un PNG de QR, se conecta al chat del emisor y clona su historial.
    private void leerQr() {
        if (out == null) { aviso("primero conecta"); return; }
        JFileChooser fc = new JFileChooser(new File("qr").exists() ? "qr" : ".");
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try {
            String contenido = QrClone.leer(fc.getSelectedFile().getAbsolutePath());
            String token = contenido.split(":")[2];
            out.write(Protocol.build(Protocol.HISTORY_REQ, token));
            out.flush();
            aviso("clonando chat con token " + token + "...");
        } catch (Exception ex) {
            aviso("no se pudo leer el QR: " + ex.getMessage());
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new ChatDesktop().setVisible(true));
    }
}
