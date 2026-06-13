package dogmsg;

// Protocolo de texto comun para los tres nodos (Java/Python/Go).
// Una linea es un mensaje, los campos van separados por | y termina en \n.
public final class Protocol {
    public static final String SEP = "|";

    public static final String REGISTER     = "REGISTER";     // REGISTER|id|tipo
    public static final String MSG          = "MSG";          // MSG|from|to|texto
    public static final String GROUP_CREATE = "GROUP_CREATE"; // GROUP_CREATE|gid|a,b,c
    public static final String GROUP_MSG    = "GROUP_MSG";    // GROUP_MSG|from|gid|texto
    public static final String FILE_BEGIN   = "FILE_BEGIN";   // FILE_BEGIN|from|to|nombre|bytes|tipo
    public static final String FILE_CHUNK   = "FILE_CHUNK";   // FILE_CHUNK|transferId|seq|b64
    public static final String FILE_END     = "FILE_END";     // FILE_END|transferId
    public static final String HISTORY_REQ  = "HISTORY_REQ";  // HISTORY_REQ|id|desdeTs
    public static final String HISTORY_DATA = "HISTORY_DATA"; // HISTORY_DATA|to|linea
    public static final String CLONE_QR     = "CLONE_QR";     // CLONE_QR|emisor|token
    public static final String SALE         = "SALE";         // SALE|from|accion|datos
    public static final String ACK          = "ACK";          // ACK|texto

    private Protocol() {}

    public static String[] parse(String line, int max) {
        return line.trim().split("\\" + SEP, max);
    }

    public static String build(String... fields) {
        return String.join(SEP, fields) + "\n";
    }
}
