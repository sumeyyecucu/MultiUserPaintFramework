package client;

import java.net.URI;

public class Client {

    private PaintWebSocketClient webSocketClient;

    public interface MessageListener {
        void onMessage(String msg);
    }

    public Client(String host, int port, MessageListener listener) {
        try {
            String serverURI = "ws://" + host + ":" + port;

            webSocketClient = new PaintWebSocketClient(new URI(serverURI)) {

            	@Override
            	public void onMessage(String message) {
            	    System.out.println("Client mesaj aldı: " + message);
            	    listener.onMessage(message);
            	}
            };

            webSocketClient.connectBlocking();

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void sendMessage(String msg) {
        if (webSocketClient != null && webSocketClient.isOpen()) {
            webSocketClient.send(msg);
        }
    }

    public void disconnect() {
        if (webSocketClient != null) {
            webSocketClient.close();
        }
    }
}