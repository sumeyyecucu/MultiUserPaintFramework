package client;

import java.net.URI;

import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;

public class PaintWebSocketClient extends WebSocketClient {

    public PaintWebSocketClient(URI serverUri) {
        super(serverUri);
    }

    @Override
    public void onOpen(ServerHandshake handshakedata) {
        System.out.println("WebSocket server'a bağlandı.");
    }

    @Override
    public void onMessage(String message) {
        System.out.println("Client mesaj aldı: " + message);
    }
    @Override
    public void onClose(int code, String reason, boolean remote) {
        System.out.println("WebSocket bağlantısı kapandı.");
    }

    @Override
    public void onError(Exception ex) {
        ex.printStackTrace();
    }
}