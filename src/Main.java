import com.sun.net.httpserver.*;
import java.io.*;
import java.net.InetSocketAddress;
import java.nio.file.*;

public class Main {
    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);


        // Endpoint Auth
        AuthHandler authHandler = new AuthHandler();
        server.createContext("/api/login", authHandler);
        server.createContext("/api/register", authHandler);
        server.createContext("/api/profilo", authHandler);
        server.createContext("/api/profilo/tutor", authHandler);

        // Endpoint Spazi e Prenotazioni - 
        SpaziHandler spaziHandler = new SpaziHandler();
        server.createContext("/api/spazi", spaziHandler);
       
        // Endpoint Tutoring e Materiali -
        TutorMaterialiHandler tutorMaterialiHandler = new TutorMaterialiHandler();
        server.createContext("/api/tutor", tutorMaterialiHandler);
        server.createContext("/api/materiali", tutorMaterialiHandler);

        // Endpoint Admin
        AdminHandler adminHandler = new AdminHandler();
        server.createContext("/api/admin", adminHandler);

        
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            if (path.equals("/")) path = "/index.html";
            Path file = Paths.get("web" + path).normalize();
            if (Files.exists(file) && !Files.isDirectory(file)) {
                String mime = path.endsWith(".css") ? "text/css" : path.endsWith(".js") ? "application/javascript" : "text/html";
                exchange.getResponseHeaders().set("Content-Type", mime + "; charset=UTF-8");
                byte[] data = Files.readAllBytes(file);
                exchange.sendResponseHeaders(200, data.length);
                try (OutputStream os = exchange.getResponseBody()) { os.write(data); }
            } else {
                exchange.sendResponseHeaders(404, -1);
            }
        });

        server.start();
        System.out.println("Server MyPoliHub avviato su: http://localhost:8080");
    }
}

