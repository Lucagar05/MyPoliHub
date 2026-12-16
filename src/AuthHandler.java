import com.sun.net.httpserver.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

public class AuthHandler implements HttpHandler {
    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            inviaRisposta(exchange, 405, "{\"errore\":\"Metodo non consentito\"}");
            return;
        }

        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String email = DataStore.estraiCampoJson(body, "email").toLowerCase();
        String password = DataStore.estraiCampoJson(body, "password");

        if ((!email.endsWith("@studenti.poliba.it") && !email.endsWith("@poliba.it")) || password.isEmpty()) {
            inviaRisposta(exchange, 401, "{\"errore\":\"Usa un'email istituzionale @studenti.poliba.it (o @poliba.it) e inserisci la password.\"}");
            return;
        }

        DataStore.Studente trovato = DataStore.studenti.stream()
            .filter(s -> s.emailIstituzionale.equalsIgnoreCase(email))
            .findFirst()
            .orElseGet(() -> {
                String username = email.split("@")[0];
                DataStore.Studente nuovo = new DataStore.Studente(
                    "U" + (DataStore.studenti.size() + 1),
                    email,
                    username,
                    "Studente",
                    "77000" + (DataStore.studenti.size() + 1),
                    "Ingegneria Informatica e dell'Automazione"
                );
                DataStore.studenti.add(nuovo);
                return nuovo;
            });

        String json = String.format(
            "{\"idUtente\":\"%s\",\"emailIstituzionale\":\"%s\",\"nome\":\"%s\",\"cognome\":\"%s\",\"matricola\":\"%s\",\"corsoDiLaurea\":\"%s\"}",
            trovato.idUtente, trovato.emailIstituzionale, trovato.nome, trovato.cognome, trovato.matricola, trovato.corsoDiLaurea
        );
        inviaRisposta(exchange, 200, json);
    }

    public static void inviaRisposta(HttpExchange ex, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }
}

