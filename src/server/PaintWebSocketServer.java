package server;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.Base64;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;

import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;

public class PaintWebSocketServer extends WebSocketServer {

    // conn -> fileId
    private final Map<WebSocket, String> clientRooms = new ConcurrentHashMap<>();

    // fileId -> SharedFile (canvas state + otomatik kayıt)
    private final Map<String, SharedFile> sharedFiles = new ConcurrentHashMap<>();

    // fileId -> owner adı
    private final Map<String, String> fileOwners = new ConcurrentHashMap<>();

    public PaintWebSocketServer(int port) {
        super(new InetSocketAddress(port));
    }

    // -------------------------------------------------------------------------
    // Lifecycle
    // -------------------------------------------------------------------------

    @Override
    public void onOpen(WebSocket conn, ClientHandshake handshake) {
        System.out.println("Yeni client bağlandı: " + conn.getRemoteSocketAddress());
    }

    @Override
    public void onClose(WebSocket conn, int code, String reason, boolean remote) {
        // Bağlantı kapanınca dosyayı diske kaydet
        String fileId = clientRooms.remove(conn);
        if (fileId != null) {
            SharedFile sf = sharedFiles.get(fileId);
            if (sf != null) sf.saveToDisk();
        }
        System.out.println("Client ayrıldı, dosya kaydedildi.");
    }

    @Override
    public void onError(WebSocket conn, Exception ex) {
        ex.printStackTrace();
    }

    @Override
    public void onStart() {
        System.out.println("WebSocket server başladı.");
    }

    // -------------------------------------------------------------------------
    // Mesaj yönlendirici
    // -------------------------------------------------------------------------

    @Override
    public void onMessage(WebSocket conn, String message) {
        

        if (message.contains("\"type\":\"CONNECT\""))     { handleConnect(conn, message);    return; }
        if (message.contains("\"type\":\"SHARE_FILE\""))  { handleShareFile(conn, message);  return; }
        if (message.contains("\"type\":\"JOIN_FILE\""))   { handleJoinFile(conn, message);   return; }
        if (message.contains("\"type\":\"DRAW\""))        { handleDraw(conn, message);       return; }

        // Pipe-delimited mesajlar (CUT / PASTE / CLEAR)
        String[] parts = message.split("\\|", -1);
        switch (parts[0]) {
            case "CUT":   handleCut(conn, parts);   break;
            case "PASTE": handlePaste(conn, parts); break;
            case "CLEAR": handleClear(conn, parts); break;
            default:
                System.out.println("Bilinmeyen mesaj: " + parts[0]);
        }
    }

    // -------------------------------------------------------------------------
    // Handler'lar
    // -------------------------------------------------------------------------

    private void handleConnect(WebSocket conn, String message) {
        String username = extractValue(message, "username");
        System.out.println("CONNECT: " + username);

        conn.send("OK");

        // Mevcut dosya listesini gönder
        if (!fileOwners.isEmpty()) {
            StringBuilder sb = new StringBuilder("FILE_LIST");
            for (Map.Entry<String, String> e : fileOwners.entrySet()) {
                sb.append("|").append(e.getKey()).append(":").append(e.getValue());
            }
            conn.send(sb.toString());
        }
    }

    private void handleShareFile(WebSocket conn, String message) {
        String fileId    = extractValue(message, "fileId");
        String imageData = extractValue(message, "imageData");
        String username  = extractValue(message, "username");
        if (username.isEmpty()) username = "owner";

        // base64 -> BufferedImage
        BufferedImage initial = decodeImage(imageData);

        // Client'tan gelen canvas boyutlarını oku
        int w = 900, h = 600;
        try {
            String ws = extractNumber(message, "width");
            String hs = extractNumber(message, "height");
            if (!ws.isEmpty()) w = Integer.parseInt(ws);
            if (!hs.isEmpty()) h = Integer.parseInt(hs);
        } catch (NumberFormatException ignored) {}

        // Resim varsa en az resim boyutunda olsun
        if (initial != null) {
            w = Math.max(w, initial.getWidth());
            h = Math.max(h, initial.getHeight());
        }

        // SharedFile oluştur (otomatik kayıt başlıyor)
        SharedFile sf = new SharedFile(fileId, username, initial, w, h);
        sharedFiles.put(fileId, sf);
        fileOwners.put(fileId, username);

        // Paylaşan kişiyi odaya al
        clientRooms.put(conn, fileId);

        // Herkese yeni dosya bildirimi (gönderen hariç)
        broadcastAllExcept(conn, "FILE_ADDED|" + fileId + "|" + username);

        // Paylaşana güncel canvas'ı gönder (sekmeyi açsın)
        conn.send("CANVAS_SYNC|" + fileId + "|" + sf.toBase64());

        System.out.println("Dosya paylaşıldı: " + fileId + " (owner: " + username + ")");
    }

    private void handleJoinFile(WebSocket conn, String message) {
        String fileId = extractValue(message, "fileId");

        SharedFile sf = sharedFiles.get(fileId);
        if (sf == null) {
            conn.send("ERROR|FILE_NOT_FOUND");
            return;
        }

        String currentRoom = clientRooms.get(conn);
        boolean alreadyInRoom = fileId.equals(currentRoom);
        clientRooms.put(conn, fileId);

        // Güncel canvas snapshot'ını gönder
        conn.send("CANVAS_SYNC|" + fileId + "|" + sf.toBase64());

        System.out.println("JOIN_FILE: " + fileId + " alreadyInRoom=" + alreadyInRoom);
    }

    private void handleDraw(WebSocket conn, String message) {
        String fileId = extractValue(message, "fileId");

        SharedFile sf = sharedFiles.get(fileId);
        if (sf != null) {
            int x1    = Integer.parseInt(extractNumber(message, "x1"));
            int y1    = Integer.parseInt(extractNumber(message, "y1"));
            int x2    = Integer.parseInt(extractNumber(message, "x2"));
            int y2    = Integer.parseInt(extractNumber(message, "y2"));
            String hex = extractValue(message, "color");
            int size  = Integer.parseInt(extractNumber(message, "size"));
            sf.applyDraw(x1, y1, x2, y2, Color.decode(hex), size);
        }

        broadcastToSameRoom(conn, fileId, message);
    }

    // CUT|fileId|x|y|w|h
    private void handleCut(WebSocket conn, String[] parts) {
        if (parts.length < 6) return;
        String fileId = parts[1];

        SharedFile sf = sharedFiles.get(fileId);
        if (sf != null) {
            sf.applyCut(
                Integer.parseInt(parts[2]), Integer.parseInt(parts[3]),
                Integer.parseInt(parts[4]), Integer.parseInt(parts[5])
            );
        }

        broadcastToSameRoom(conn, fileId, String.join("|", parts));
    }

    // PASTE|fileId|x|y|base64
    private void handlePaste(WebSocket conn, String[] parts) {
        if (parts.length < 5) return;
        String fileId = parts[1];

        SharedFile sf = sharedFiles.get(fileId);
        if (sf != null) {
            BufferedImage img = decodeImage(parts[4]);
            if (img != null) {
                sf.applyPaste(Integer.parseInt(parts[2]), Integer.parseInt(parts[3]), img);
            }
        }

        broadcastToSameRoom(conn, fileId, String.join("|", parts));
    }

    // CLEAR|fileId
    private void handleClear(WebSocket conn, String[] parts) {
        if (parts.length < 2) return;
        String fileId = parts[1];

        SharedFile sf = sharedFiles.get(fileId);
        if (sf != null) sf.applyClear();

        broadcastToSameRoom(conn, fileId, String.join("|", parts));
    }

    // -------------------------------------------------------------------------
    // Yardımcılar
    // -------------------------------------------------------------------------

    private void broadcastToSameRoom(WebSocket sender, String fileId, String message) {
        int sent = 0;
        for (Map.Entry<WebSocket, String> entry : clientRooms.entrySet()) {
            WebSocket client = entry.getKey();
            if (client != sender && fileId.equals(entry.getValue()) && client.isOpen()) {
                client.send(message);
                sent++;
            }
        }
        
    }

    private void broadcastAllExcept(WebSocket sender, String message) {
        for (WebSocket client : getConnections()) {
            if (client != sender && client.isOpen()) client.send(message);
        }
    }

    /** JSON string alanı çıkar: "key":"value" */
    private String extractValue(String json, String key) {
        String search = "\"" + key + "\":\"";
        int start = json.indexOf(search);
        if (start == -1) return "";
        start += search.length();
        int end = json.indexOf("\"", start);
        if (end == -1) return "";
        return json.substring(start, end);
    }

    /** JSON sayı alanı çıkar: "key":123 */
    private String extractNumber(String json, String key) {
        String search = "\"" + key + "\":";
        int start = json.indexOf(search);
        if (start == -1) return "0";
        start += search.length();
        int end1 = json.indexOf(",", start);
        int end2 = json.indexOf("}", start);
        int end = (end1 == -1) ? end2 : (end2 == -1) ? end1 : Math.min(end1, end2);
        return json.substring(start, end).trim();
    }

    private BufferedImage decodeImage(String b64) {
        if (b64 == null || b64.isEmpty()) return null;
        try {
            byte[] bytes = Base64.getDecoder().decode(b64);
            return ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (Exception e) {
            return null;
        }
    }
}