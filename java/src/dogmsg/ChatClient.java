package dogmsg;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

// Cliente de consola para probar el nodo de mensajes.
// El cliente final del desktop sera Swing, este sirve para la demo rapida.
//   java -cp out dogmsg.ChatClient 127.0.0.1 8899 melissa [clave]
// Para enviar se escribe:  <idDestino> <mensaje>
// Si se pasa una clave, los mensajes viajan cifrados (E2E): el cliente cifra
// antes de enviar y descifra al recibir; el servidor solo ve el texto cifrado.
public class ChatClient {
    public static void main(String[] args) throws IOException {
        String host = args.length > 0 ? args[0] : "127.0.0.1";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 8899;
        String myId = args.length > 2 ? args[2] : "anon";
        String clave = args.length > 3 ? args[3] : null;

        Socket s = new Socket(host, port);
        var out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));
        var in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));

        out.write(Protocol.build(Protocol.REGISTER, myId, "desktop"));
        out.flush();

        new Thread(() -> {
            String line;
            try {
                while ((line = in.readLine()) != null) {
                    System.out.println("  << " + descifraSiHaceFalta(line, clave));
                }
            } catch (IOException ignored) {}
        }).start();

        Scanner sc = new Scanner(System.in);
        System.out.println("[" + myId + "] escribe:  <idDestino> <mensaje>");
        while (sc.hasNextLine()) {
            String input = sc.nextLine();

            if (input.startsWith("SALE|") || input.startsWith("HISTORY_REQ|")) {
                out.write(input + "\n");
                out.flush();
                continue;
            }

            String[] p = input.split(" ", 2);
            if (p.length < 2) continue;
            String payload = p[1];
            if (clave != null) {
                try { payload = Crypto.cifrar(payload, clave); } catch (Exception e) { e.printStackTrace(); }
            }
            out.write(Protocol.build(Protocol.MSG, myId, p[0], payload));
            out.flush();
        }
    }

    // Descifra el payload de un MSG si hay clave; lo demas pasa sin tocar.
    private static String descifraSiHaceFalta(String line, String clave) {
        if (clave == null || !line.startsWith(Protocol.MSG + "|")) return line;
        String[] f = Protocol.parse(line, 4);
        if (f.length < 4) return line;
        try {
            return Protocol.MSG + "|" + f[1] + "|" + f[2] + "|" + Crypto.descifrar(f[3], clave);
        } catch (Exception e) {
            return line + "  (no se pudo descifrar)";
        }
    }
}
