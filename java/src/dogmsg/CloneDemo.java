package dogmsg;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

// Prueba del clonado por QR de punta a punta, sin UI.
// 1) un cliente con historial pide token
// 2) se genera un PNG con QR (host:puerto:token)
// 3) se lee el PNG y se pide el historial con ese token
//   java -cp "out:lib/*" dogmsg.CloneDemo 127.0.0.1 8970
public class CloneDemo {
    public static void main(String[] args) throws Exception {
        String host = args.length > 0 ? args[0] : "127.0.0.1";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 8970;

        // dejar historial para "ana"
        try (Socket s = new Socket(host, port)) {
            var out = writer(s);
            out.write(Protocol.build(Protocol.REGISTER, "ana", "mobile"));
            out.write(Protocol.build(Protocol.MSG, "ana", "luis", "hola luis"));
            out.write(Protocol.build(Protocol.MSG, "luis", "ana", "que tal ana"));
            out.flush();
            Thread.sleep(300);
        }

        // ana pide token para su QR
        String token;
        try (Socket s = new Socket(host, port)) {
            var out = writer(s);
            var in = reader(s);
            out.write(Protocol.build(Protocol.REGISTER, "ana2", "mobile"));
            out.write(Protocol.build(Protocol.CLONE_QR, "ana", "REQUEST"));
            out.flush();
            String resp = leerHasta(in, Protocol.CLONE_QR);
            token = Protocol.parse(resp, 3)[2];
            System.out.println("token recibido: " + token);
        }

        // generar y leer el QR
        String contenido = host + ":" + port + ":" + token;
        QrClone.generar(contenido, "/tmp/clone_qr.png");
        String leido = QrClone.leer("/tmp/clone_qr.png");
        String tokenLeido = leido.split(":")[2];

        // el desktop nuevo presenta el token y clona el historial de ana
        try (Socket s = new Socket(host, port)) {
            var out = writer(s);
            var in = reader(s);
            out.write(Protocol.build(Protocol.REGISTER, "ana-desktop", "desktop"));
            out.write(Protocol.build(Protocol.HISTORY_REQ, tokenLeido));
            out.flush();
            System.out.println("--- historial clonado ---");
            String line;
            while ((line = in.readLine()) != null) {
                System.out.println("  " + line);
                if (line.startsWith(Protocol.ACK + "|history_end")) break;
            }
        }
    }

    private static BufferedWriter writer(Socket s) throws IOException {
        return new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));
    }
    private static BufferedReader reader(Socket s) throws IOException {
        return new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
    }
    private static String leerHasta(BufferedReader in, String cmd) throws IOException {
        String line;
        while ((line = in.readLine()) != null) if (line.startsWith(cmd + "|")) return line;
        return "";
    }
}
