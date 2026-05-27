package server;

public class Server {

    public static void main(String[] args) {
        PaintWebSocketServer server = new PaintWebSocketServer(5005);
        server.start();

        System.out.println("Server çalışıyor: ws://localhost:5005");
    }
}