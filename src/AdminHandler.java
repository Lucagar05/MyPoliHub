import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class AdminHandler implements HttpHandler {
    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        String method = exchange.getRequestMethod();

        if (path.equals("/api/admin/tutor") && method.equalsIgnoreCase("GET")) {
            gestisciListaTutor(exchange);
            return;
        }
        if (path.equals("/api/admin/tutor/verifica") && method.equalsIgnoreCase("POST")) {
            gestisciVerificaVoto(exchange);
            return;
        }
        if (path.equals("/api/admin/prenotazioni") && method.equalsIgnoreCase("GET")) {
            gestisciListaPrenotazioni(exchange);
            return;
        }
        if (path.equals("/api/admin/prenotazioni/cancella") && method.equalsIgnoreCase("POST")) {
            gestisciCancellaPrenotazione(exchange);
            return;
        }
        if (path.equals("/api/admin/report") && method.equalsIgnoreCase("GET")) {
            gestisciReport(exchange);
            return;
        }

        AuthHandler.inviaRisposta(exchange, 404, "{\"errore\":\"Endpoint admin non trovato\"}");
    }

    private void gestisciListaTutor(HttpExchange exchange) throws IOException {
        StringBuilder json = new StringBuilder("[");
        boolean first = true;
        for (DataStore.Studente s : DataStore.studenti) {
            if (s.profiloTutor == null || !s.profiloTutor.attivo) continue;
            for (DataStore.CompetenzaTutor c : s.profiloTutor.competenze) {
                if (!first) json.append(",");
                first = false;
                json.append(String.format(
                    "{\"idUtente\":\"%s\",\"nome\":\"%s\",\"cognome\":\"%s\",\"matricola\":\"%s\",\"email\":\"%s\",\"insegnamento\":\"%s\",\"codice\":\"%s\",\"voto\":%d,\"verificato\":%b}",
                    esc(s.idUtente), esc(s.nome), esc(s.cognome), esc(s.matricola),
                    esc(s.emailIstituzionale), esc(c.insegnamento.nome), esc(c.insegnamento.codiceInsegnamento),
                    c.votoConseguito, c.verificato
                ));
            }
        }
        json.append("]");
        AuthHandler.inviaRisposta(exchange, 200, json.toString());
    }

    private void gestisciVerificaVoto(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String idUtente = DataStore.estraiCampoJson(body, "idUtente");
        String insegnamento = DataStore.estraiCampoJson(body, "insegnamento");
        boolean verificato = "true".equalsIgnoreCase(DataStore.estraiCampoJson(body, "verificato"));

        for (DataStore.Studente s : DataStore.studenti) {
            if (!s.idUtente.equals(idUtente) || s.profiloTutor == null) continue;
            for (DataStore.CompetenzaTutor c : s.profiloTutor.competenze) {
                if (c.insegnamento.nome.equalsIgnoreCase(insegnamento)) {
                    c.verificato = verificato;
                    AuthHandler.inviaRisposta(exchange, 200, "{\"ok\":true,\"messaggio\":\"Stato verifica aggiornato.\"}");
                    return;
                }
            }
        }
        AuthHandler.inviaRisposta(exchange, 404, "{\"errore\":\"Tutor o insegnamento non trovato.\"}");
    }

    private void gestisciListaPrenotazioni(HttpExchange exchange) throws IOException {
        List<SpaziHandler.Prenotazione> lista = SpaziHandler.getTuttePrenotazioni();
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < lista.size(); i++) {
            SpaziHandler.Prenotazione p = lista.get(i);
            if (i > 0) json.append(",");
            json.append(String.format(
                "{\"idPrenotazione\":\"%s\",\"spazioId\":\"%s\",\"nomeSpazio\":\"%s\",\"matricola\":\"%s\",\"data\":\"%s\",\"oraInizio\":\"%s\",\"oraFine\":\"%s\"}",
                esc(p.idPrenotazione), esc(p.spazioId), esc(p.nomeSpazio),
                esc(p.matricola), esc(p.data), esc(p.oraInizio), esc(p.oraFine)
            ));
        }
        json.append("]");
        AuthHandler.inviaRisposta(exchange, 200, json.toString());
    }

    private void gestisciCancellaPrenotazione(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String idPrenotazione = DataStore.estraiCampoJson(body, "idPrenotazione");
        boolean rimossa = SpaziHandler.cancellaPrenotazioneById(idPrenotazione);
        if (rimossa) {
            AuthHandler.inviaRisposta(exchange, 200, "{\"ok\":true,\"messaggio\":\"Prenotazione cancellata dalla segreteria.\"}");
        } else {
            AuthHandler.inviaRisposta(exchange, 404, "{\"errore\":\"Prenotazione non trovata.\"}");
        }
    }

    private void gestisciReport(HttpExchange exchange) throws IOException {
        List<SpaziHandler.Prenotazione> lista = SpaziHandler.getTuttePrenotazioni();
        long tutorAttivi = DataStore.studenti.stream()
            .filter(s -> s.profiloTutor != null && s.profiloTutor.attivo)
            .count();
        String ufficio = DataStore.amministratori.isEmpty() ? "Segreteria" : DataStore.amministratori.get(0).ufficioSegreteria;
        String testo = String.format(
            "Report %s - Spazi censiti: %d | Prenotazioni attive: %d | Tutor attivi: %d",
            ufficio, SpaziHandler.getNumeroSpazi(), lista.size(), tutorAttivi
        );
        AuthHandler.inviaRisposta(exchange, 200, String.format(
            "{\"report\":\"%s\",\"spazi\":%d,\"prenotazioniAttive\":%d,\"tutorAttivi\":%d}",
            esc(testo), SpaziHandler.getNumeroSpazi(), lista.size(), tutorAttivi
        ));
    }

    private String esc(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
