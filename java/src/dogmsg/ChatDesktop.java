package dogmsg;

import javax.swing.*;
import java.awt.*;
import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

// Cliente desktop con ventana, como el Dog Messenger del enunciado.
// Reusa el mismo protocolo, cifrado y clonado por QR del cliente de consola.
//   java -cp "out:lib/*" dogmsg.ChatDesktop
public class ChatDesktop extends JFrame {

    private final JTextArea chat = new JTextArea();
    private final JTextField destino = new JTextField(8);
    private final JTextField mensaje = new JTextField(20);
    private final JTextField clave = new JTextField(8);

    private BufferedWriter out;
    private BufferedReader in;
    private String myId;
    private String claveActual;

    public ChatDesktop() {
        super("Dog Messenger");
        setSize(420, 560);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLayout(new BorderLayout());

        add(barraConexion(), BorderLayout.NORTH);

        chat.setEditable(false);
        chat.setLineWrap(true);
        add(new JScrollPane(chat), BorderLayout.CENTER);

        add(barraEnvio(), BorderLayout.SOUTH);
    }

    private JPanel barraConexion() {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JTextField host = new JTextField("127.0.0.1", 9);
        JTextField puerto = new JTextField("8899", 5);
        JTextField id = new JTextField("yo", 6);
        JButton conectar = new JButton("Conectar");
        p.add(new JLabel("host")); p.add(host);
        p.add(new JLabel("puerto")); p.add(puerto);
        p.add(new JLabel("id")); p.add(id);
        p.add(new JLabel("clave")); p.add(clave);
        p.add(conectar);
        conectar.addActionListener(e ->
            conectar(host.getText().trim(), Integer.parseInt(puerto.getText().trim()), id.getText().trim()));
        return p;
    }

    private JPanel barraEnvio() {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton enviar = new JButton("Enviar");
        JButton qr = new JButton("QR clon");
        p.add(new JLabel("para")); p.add(destino);
        p.add(mensaje); p.add(enviar); p.add(qr);
        enviar.addActionListener(e -> enviar());
        mensaje.addActionListener(e -> enviar());
        qr.addActionListener(e -> emitirQr());
        return p;
    }

    private void conectar(String host, int port, String id) {
        try {
            Socket s = new Socket(host, port);
            out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));
            in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            myId = id;
            claveActual = clave.getText().trim().isEmpty() ? null : clave.getText().trim();
            out.write(Protocol.build(Protocol.REGISTER, myId, "desktop"));
            out.flush();
            mostrar("conectado como " + myId);
            new Thread(this::escuchar).start();
        } catch (IOException ex) {
            mostrar("no se pudo conectar: " + ex.getMessage());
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
                    mostrar(f[1] + ": " + texto);
                } else if (line.startsWith(Protocol.HISTORY_DATA + "|")) {
                    mostrar("[historial] " + line);
                } else {
                    mostrar(line);
                }
            }
        } catch (IOException ex) {
            mostrar("conexion cerrada");
        }
    }

    private void enviar() {
        if (out == null) { mostrar("primero conecta"); return; }
        String to = destino.getText().trim();
        String texto = mensaje.getText().trim();
        if (to.isEmpty() || texto.isEmpty()) return;
        try {
            String payload = texto;
            if (claveActual != null) payload = Crypto.cifrar(texto, claveActual);
            out.write(Protocol.build(Protocol.MSG, myId, to, payload));
            out.flush();
            mostrar("yo -> " + to + ": " + texto);
            mensaje.setText("");
        } catch (Exception ex) {
            mostrar("error al enviar: " + ex.getMessage());
        }
    }

    private void emitirQr() {
        if (out == null) { mostrar("primero conecta"); return; }
        try {
            out.write(Protocol.build(Protocol.CLONE_QR, myId, "REQUEST"));
            out.flush();
            mostrar("token de clonado solicitado, revisa el QR en /tmp/clone_qr.png");
        } catch (IOException ex) {
            mostrar("error al pedir QR: " + ex.getMessage());
        }
    }

    private void mostrar(String texto) {
        SwingUtilities.invokeLater(() -> chat.append(texto + "\n"));
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new ChatDesktop().setVisible(true));
    }
}
