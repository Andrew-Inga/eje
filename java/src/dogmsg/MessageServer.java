package dogmsg;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

// Nodo de mensajes del Dog Messenger. Socket NIO no bloqueante con Selector,
// igual que el ejemplo de clase pero enrutando a un destino en vez de broadcast.
//   javac -d out src/dogmsg/*.java
//   java -cp out dogmsg.MessageServer 8899
public class MessageServer {

    private final int port;
    private Selector selector;

    private final Map<String, SocketChannel> clients = new ConcurrentHashMap<>();
    private final Map<String, Set<String>> groups = new ConcurrentHashMap<>();
    private final Map<String, List<String>> history = new ConcurrentHashMap<>();
    private final Map<String, String> cloneTokens = new ConcurrentHashMap<>(); // token -> idEmisor

    private final Map<SocketChannel, StringBuilder> inbuf = new HashMap<>();
    private final Map<SocketChannel, Deque<ByteBuffer>> outq = new HashMap<>();
    private final Map<SocketChannel, String> idByChannel = new HashMap<>();

    // transferencias de archivo en curso: puente abierto hacia el nodo Python
    private final Map<String, java.io.BufferedWriter> fileBridges = new ConcurrentHashMap<>();
    private final Map<String, String[]> fileDest = new ConcurrentHashMap<>(); // transferId -> {from,to,nombre}
    private static final int PYTHON_PORT = 8081;

    public MessageServer(int port) { this.port = port; }

    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 8899;
        new MessageServer(port).start();
    }

    public void start() throws IOException {
        selector = Selector.open();
        ServerSocketChannel ssc = ServerSocketChannel.open();
        ssc.configureBlocking(false);
        ssc.bind(new InetSocketAddress(port));
        ssc.register(selector, SelectionKey.OP_ACCEPT);
        System.out.println("[MessageServer] escuchando en puerto " + port);

        while (true) {
            selector.select();
            Iterator<SelectionKey> it = selector.selectedKeys().iterator();
            while (it.hasNext()) {
                SelectionKey key = it.next();
                it.remove();
                if (!key.isValid()) continue;
                try {
                    if (key.isAcceptable()) accept(key);
                    else if (key.isReadable()) read(key);
                    else if (key.isWritable()) write(key);
                } catch (IOException e) {
                    closeChannel((SocketChannel) key.channel());
                }
            }
        }
    }

    private void accept(SelectionKey key) throws IOException {
        ServerSocketChannel ssc = (ServerSocketChannel) key.channel();
        SocketChannel sc = ssc.accept();
        sc.configureBlocking(false);
        sc.register(selector, SelectionKey.OP_READ);
        inbuf.put(sc, new StringBuilder());
        outq.put(sc, new ArrayDeque<>());
        System.out.println("[+] cliente conectado: " + sc.getRemoteAddress());
    }

    private void read(SelectionKey key) throws IOException {
        SocketChannel sc = (SocketChannel) key.channel();
        ByteBuffer buf = ByteBuffer.allocate(4096);
        int n = sc.read(buf);
        if (n == -1) { closeChannel(sc); return; }
        buf.flip();
        StringBuilder acc = inbuf.get(sc);
        acc.append(StandardCharsets.UTF_8.decode(buf));
        int nl;
        while ((nl = acc.indexOf("\n")) >= 0) {
            String line = acc.substring(0, nl);
            acc.delete(0, nl + 1);
            if (!line.isBlank()) handle(sc, line);
        }
    }

    private void handle(SocketChannel sc, String line) {
        String[] f = Protocol.parse(line, 4);
        switch (f[0]) {
            case Protocol.REGISTER -> {
                String id = f[1];
                clients.put(id, sc);
                idByChannel.put(sc, id);
                history.computeIfAbsent(id, k -> new ArrayList<>());
                System.out.println("[register] " + id);
                send(sc, Protocol.build(Protocol.ACK, "registered " + id));
            }
            case Protocol.MSG -> {
                String from = f[1], to = f[2], payload = f.length > 3 ? f[3] : "";
                String out = Protocol.build(Protocol.MSG, from, to, payload);
                // guardar en ambos historiales para que el clon vea enviados y recibidos
                history.computeIfAbsent(to, k -> new ArrayList<>()).add(out.trim());
                history.computeIfAbsent(from, k -> new ArrayList<>()).add(out.trim());
                deliver(to, out);
            }
            case Protocol.GROUP_CREATE -> {
                groups.put(f[1], new LinkedHashSet<>(Arrays.asList(f[2].split(","))));
                System.out.println("[group] " + f[1] + " = " + groups.get(f[1]));
            }
            case Protocol.GROUP_MSG -> {
                String from = f[1], gid = f[2], payload = f.length > 3 ? f[3] : "";
                String out = Protocol.build(Protocol.GROUP_MSG, from, gid, payload);
                for (String m : groups.getOrDefault(gid, Set.of()))
                    if (!m.equals(from)) deliver(m, out);
            }
            case Protocol.CLONE_QR -> {
                // El emisor pide un token para su QR: CLONE_QR|emisor|REQUEST
                String emisor = f[1];
                String token = "TK" + Math.abs((emisor + clients.size() + history.hashCode()).hashCode());
                cloneTokens.put(token, emisor);
                System.out.println("[clone] token " + token + " para " + emisor);
                send(sc, Protocol.build(Protocol.CLONE_QR, emisor, token));
            }
            case Protocol.HISTORY_REQ -> {
                // El lector del QR pide historial presentando el token: HISTORY_REQ|token
                String token = f[1];
                String emisor = cloneTokens.get(token);
                if (emisor == null) {
                    send(sc, Protocol.build(Protocol.ACK, "token invalido"));
                    break;
                }
                for (String h : history.getOrDefault(emisor, List.of()))
                    send(sc, Protocol.build(Protocol.HISTORY_DATA, emisor, h));
                send(sc, Protocol.build(Protocol.ACK, "history_end " + emisor));
            }
            case Protocol.SALE -> {
                // Conectar al nodo Go en el puerto 8082
                try (java.net.Socket socketGo = new java.net.Socket("127.0.0.1", 8082);
                    java.io.BufferedWriter outGo = new java.io.BufferedWriter(new java.io.OutputStreamWriter(socketGo.getOutputStream()));
                    java.io.BufferedReader inGo = new java.io.BufferedReader(new java.io.InputStreamReader(socketGo.getInputStream()))) {
                    
                    outGo.write(line + "\n");
                    outGo.flush();
                    
                    // el nodo Go responde una linea por comando (MSG o ACK)
                    String respuestaGo = inGo.readLine();
                    if (respuestaGo != null && !respuestaGo.isBlank()) {
                        // se entrega directo al cliente que pidio la venta, sea MSG o ACK
                        send(sc, respuestaGo + "\n");
                    }
                } catch (Exception e) {
                    send(sc, Protocol.build(Protocol.ACK, "Error: Nodo de ventas offline."));
                }
            }
            case Protocol.FILE_BEGIN -> {
                // FILE_BEGIN|from|to|nombre|bytes|tipo -> abrir puente al nodo Python
                String[] g = Protocol.parse(line, 6);
                String from = g[1], to = g[2], nombre = g[3];
                String tid = from + "-" + nombre;
                try {
                    java.net.Socket py = new java.net.Socket("127.0.0.1", PYTHON_PORT);
                    var w = new java.io.BufferedWriter(new java.io.OutputStreamWriter(py.getOutputStream()));
                    w.write(line + "\n");
                    w.flush();
                    fileBridges.put(tid, w);
                    fileDest.put(tid, new String[]{from, to, nombre});
                    System.out.println("[file] inicia " + tid + " -> " + to);
                } catch (Exception e) {
                    send(sc, Protocol.build(Protocol.ACK, "Error: nodo de archivos offline"));
                }
            }
            case Protocol.FILE_CHUNK -> {
                // FILE_CHUNK|transferId|seq|b64 -> reenviar el trozo al Python
                var w = fileBridges.get(f[1]);
                if (w != null) {
                    try { w.write(line + "\n"); w.flush(); } catch (Exception ignored) {}
                }
            }
            case Protocol.FILE_END -> {
                // FILE_END|transferId -> cerrar el puente y avisar al destinatario
                String tid = f[1];
                var w = fileBridges.remove(tid);
                String[] d = fileDest.remove(tid);
                if (w != null) {
                    try { w.write(line + "\n"); w.flush(); w.close(); } catch (Exception ignored) {}
                }
                if (d != null) {
                    String aviso = Protocol.build(Protocol.MSG, d[0], d[1], "[archivo recibido: " + d[2] + "]");
                    history.computeIfAbsent(d[1], k -> new ArrayList<>()).add(aviso.trim());
                    deliver(d[1], aviso);
                    send(sc, Protocol.build(Protocol.ACK, "archivo enviado: " + d[2]));
                }
            }
            // SALE va al nodo Go
            default -> System.out.println("[?] comando no manejado: " + line);
        }
    }

    private void deliver(String toId, String line) {
        SocketChannel sc = clients.get(toId);
        if (sc != null && sc.isOpen()) send(sc, line);
        else System.out.println("[deliver] destino offline: " + toId);
    }

    private void send(SocketChannel sc, String line) {
        outq.get(sc).add(ByteBuffer.wrap(line.getBytes(StandardCharsets.UTF_8)));
        SelectionKey k = sc.keyFor(selector);
        if (k != null && k.isValid()) k.interestOps(k.interestOps() | SelectionKey.OP_WRITE);
        selector.wakeup();
    }

    private void write(SelectionKey key) throws IOException {
        SocketChannel sc = (SocketChannel) key.channel();
        Deque<ByteBuffer> q = outq.get(sc);
        while (!q.isEmpty()) {
            ByteBuffer b = q.peek();
            sc.write(b);
            if (b.hasRemaining()) return;
            q.poll();
        }
        key.interestOps(SelectionKey.OP_READ);
    }

    private void closeChannel(SocketChannel sc) {
        try { sc.close(); } catch (IOException ignored) {}
        String id = idByChannel.remove(sc);
        if (id != null) clients.remove(id);
        inbuf.remove(sc);
        outq.remove(sc);
        System.out.println("[-] cliente desconectado" + (id != null ? ": " + id : ""));
    }
}
