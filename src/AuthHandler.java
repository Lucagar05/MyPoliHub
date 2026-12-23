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

        String path = exchange.getRequestURI().getPath();
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);

                if ("/api/register".equals(path)) {
            gestisciRegistrazione(exchange, body);
        } else if ("/api/profilo".equals(path)) {
            gestisciAggiornaProfilo(exchange, body);
        } else if ("/api/profilo/tutor".equals(path)) {
            gestisciToggleTutor(exchange, body);
        } else {
            gestisciLogin(exchange, body);
        }

    }

        private void gestisciLogin(HttpExchange exchange, String body) throws IOException {
        String email = DataStore.estraiCampoJson(body, "email").toLowerCase().trim();
        String password = DataStore.estraiCampoJson(body, "password").trim();

        if ((!email.endsWith("@studenti.poliba.it") && !email.endsWith("@poliba.it")) || password.isEmpty()) {
            inviaRisposta(exchange, 401, "{\"errore\":\"Usa un'email istituzionale @studenti.poliba.it (o @poliba.it) e inserisci la password.\"}");
            return;
        }

        // 1. Controllo se è uno Studente
        DataStore.Studente trovato = DataStore.studenti.stream()
            .filter(s -> s.emailIstituzionale.equalsIgnoreCase(email))
            .findFirst()
            .orElse(null);

        if (trovato != null) {
            if (!trovato.passwordHash.equals(DataStore.hashPassword(password))) {
                inviaRisposta(exchange, 401, "{\"errore\":\"Email o password errati.\"}");
                return;
            }
            inviaRisposta(exchange, 200, studentToJson(trovato));
            return;
        }

        // 2. Controllo se è un account Segreteria (AmministratoreSpazi)
        DataStore.AmministratoreSpazi admin = DataStore.amministratori.stream()
            .filter(a -> a.emailIstituzionale.equalsIgnoreCase(email))
            .findFirst()
            .orElse(null);

        if (admin == null || !admin.passwordHash.equals(DataStore.hashPassword(password))) {
            inviaRisposta(exchange, 401, "{\"errore\":\"Email o password errati.\"}");
            return;
        }

        String adminJson = String.format(
            "{\"idUtente\":\"%s\",\"emailIstituzionale\":\"%s\",\"nome\":\"%s\",\"cognome\":\"%s\",\"ufficioSegreteria\":\"%s\",\"ruolo\":\"ADMIN\"}",
            admin.idUtente, admin.emailIstituzionale, admin.nome, admin.cognome, admin.ufficioSegreteria
        );
        inviaRisposta(exchange, 200, adminJson);
    }


    private void gestisciRegistrazione(HttpExchange exchange, String body) throws IOException {
        String email = DataStore.estraiCampoJson(body, "email").toLowerCase().trim();
        String password = DataStore.estraiCampoJson(body, "password").trim();
        String nome = DataStore.estraiCampoJson(body, "nome").trim();
        String cognome = DataStore.estraiCampoJson(body, "cognome").trim();
        String matricola = DataStore.estraiCampoJson(body, "matricola").trim();
        String corsoDiLaurea = DataStore.estraiCampoJson(body, "corsoDiLaurea").trim();

        if ((!email.endsWith("@studenti.poliba.it") && !email.endsWith("@poliba.it")) || password.isEmpty() || nome.isEmpty() || cognome.isEmpty() || matricola.isEmpty() || corsoDiLaurea.isEmpty()) {
            inviaRisposta(exchange, 400, "{\"errore\":\"Compila tutti i campi richiesti con un'email istituzionale @studenti.poliba.it (o @poliba.it).\"}");
            return;
        }

        if (DataStore.studenti.stream().anyMatch(s -> s.emailIstituzionale.equalsIgnoreCase(email))) {
            inviaRisposta(exchange, 409, "{\"errore\":\"Email già registrata.\"}");
            return;
        }

        String nuovoId = String.format("U%02d", DataStore.studenti.size() + 1);
        DataStore.Studente nuovo = new DataStore.Studente(nuovoId, email, nome, cognome, matricola, corsoDiLaurea, password);
        DataStore.studenti.add(nuovo);

        inviaRisposta(exchange, 201, studentToJson(nuovo));
    }

    private void gestisciAggiornaProfilo(HttpExchange exchange, String body) throws IOException {
        String idUtente = DataStore.estraiCampoJson(body, "idUtente").trim();
        String nome = DataStore.estraiCampoJson(body, "nome").trim();
        String cognome = DataStore.estraiCampoJson(body, "cognome").trim();
        String corsoDiLaurea = DataStore.estraiCampoJson(body, "corsoDiLaurea").trim();

        DataStore.Studente trovato = DataStore.studenti.stream()
            .filter(s -> s.idUtente.equals(idUtente))
            .findFirst()
            .orElse(null);

        if(trovato == null) {
            inviaRisposta(exchange, 404, "{\"errore\":\"Utente non trovato.\"}");
            return;
        }
        if(nome.isEmpty() || cognome.isEmpty()) {
            inviaRisposta(exchange, 400, "{\"errore\":\"Compila tutti i campi richiesti.\"}");
            return;
        }

        trovato.aggiornaProfilo(nome, cognome);
        if(!corsoDiLaurea.isEmpty()) {
            trovato.corsoDiLaurea = corsoDiLaurea;
        }

        inviaRisposta(exchange, 200, studentToJson(trovato));
    }

        private void gestisciToggleTutor(HttpExchange exchange, String body) throws IOException {
        String idUtente = DataStore.estraiCampoJson(body, "idUtente").trim();
        boolean attivo = "true".equalsIgnoreCase(DataStore.estraiCampoJson(body, "attivo").trim());
        String descrizione = DataStore.estraiCampoJson(body, "descrizione").trim();
        String competenzeStr = DataStore.estraiCampoJson(body, "competenze").trim();

        DataStore.Studente trovato = DataStore.studenti.stream()
            .filter(s -> s.idUtente.equals(idUtente))
            .findFirst()
            .orElse(null);

        if (trovato == null) {
            inviaRisposta(exchange, 404, "{\"errore\":\"Utente non trovato.\"}");
            return;
        }

        if (attivo) {
            String desc = descrizione.isEmpty() ? "Disponibile per supporto e ripetizioni" : descrizione;
            trovato.attivaProfiloTutor(desc);

            if (!competenzeStr.isEmpty()) {
                trovato.profiloTutor.competenze.clear();
                for (String raw : competenzeStr.split(",")) {
    String voce = raw.trim();
    if (voce.isEmpty()) continue;

    String[] parti = voce.split(":");
    String chiaveIns = parti[0].trim();
    int voto = 0;
    if (parti.length > 1) {
        try {
            voto = Integer.parseInt(parti[1].trim());
        } catch (NumberFormatException ignored) {}
    }
    if (chiaveIns.isEmpty()) continue;

    DataStore.Insegnamento ins = DataStore.insegnamenti.stream()
        .filter(i -> i.nome.equalsIgnoreCase(chiaveIns) || i.codiceInsegnamento.equalsIgnoreCase(chiaveIns))
        .findFirst()
        .orElseGet(() -> {
            DataStore.Insegnamento nuovo = new DataStore.Insegnamento("CUSTOM", chiaveIns, 6, 1);
            DataStore.insegnamenti.add(nuovo);
            return nuovo;
        });

    trovato.profiloTutor.competenze.add(new DataStore.CompetenzaTutor(ins, voto, false));
}

            }
        } else {
            trovato.disattivaProfiloTutor();
        }

        inviaRisposta(exchange, 200, studentToJson(trovato));
    }


        public static String studentToJson(DataStore.Studente s) {
        boolean isTutor = s.profiloTutor != null && s.profiloTutor.attivo;
        String descTutor = (s.profiloTutor != null && s.profiloTutor.descrizioneTutor != null)
            ? s.profiloTutor.descrizioneTutor : "";
        String competenze = "";
        if (s.profiloTutor != null && s.profiloTutor.competenze != null) {
            competenze = s.profiloTutor.competenze.stream()
                .map(c -> c.insegnamento.nome)
                .reduce((a, b) -> a + ", " + b)
                .orElse("");
        }
        return String.format(
            "{\"idUtente\":\"%s\",\"emailIstituzionale\":\"%s\",\"nome\":\"%s\",\"cognome\":\"%s\",\"matricola\":\"%s\",\"corsoDiLaurea\":\"%s\",\"tutorAttivo\":%b,\"descrizioneTutor\":\"%s\",\"competenze\":\"%s\",\"ruolo\":\"STUDENTE\"}",
            s.idUtente, s.emailIstituzionale, s.nome, s.cognome, s.matricola, s.corsoDiLaurea, isTutor, descTutor, competenze
        );
    }


    public static void inviaRisposta(HttpExchange ex, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }
}

