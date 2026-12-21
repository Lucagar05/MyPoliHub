import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.Set;

public class TutorMaterialiHandler implements HttpHandler {
    private static final Set<String> FORMATI_AMMESSI = Set.of("PDF", "PNG", "JPG");
    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        String method = exchange.getRequestMethod();

        // Gestione Tutor
        if (path.equals("/api/tutor") && method.equals("GET")) {
            gestisciListaTutor(exchange);
            return;
        }

        // Gestione Materiali (lettura e caricamento)
        if (path.equals("/api/materiali") && method.equals("GET")) {
            gestisciListaMateriali(exchange);
            return;
        }
        if (path.equals("/api/materiali") && method.equals("POST")) {
            gestisciNuovoMateriale(exchange);
            return;
        }
        if (path.equals("/api/materiali/download") && method.equals("POST")) {
          gestisciDownloadMateriale(exchange);
          return;
      }

        AuthHandler.inviaRisposta(exchange, 404, "{\"errore\":\"Endpoint non trovato\"}");
    }

    // 1. Restituisce la lista dei tutor attivi (con filtri opzionali corso e votoMin)
    private void gestisciListaTutor(HttpExchange exchange) throws IOException {
        String query = exchange.getRequestURI().getQuery();
        String filtroCorso = estraiParametroQuery(query, "corso").toLowerCase();
        String filtroCdl = estraiParametroQuery(query, "corsoDiLaurea").toLowerCase();
        String votoMinStr = estraiParametroQuery(query, "votoMin");
        int votoMin = 0;
        try {
            if (!votoMinStr.isEmpty()) votoMin = Integer.parseInt(votoMinStr);
        } catch (NumberFormatException ignored) {}

        StringBuilder json = new StringBuilder("[");
        boolean primo = true;

        for (DataStore.Studente s : DataStore.studenti) {
            if (s.profiloTutor == null || !s.profiloTutor.attivo) continue;
            if (!filtroCdl.isEmpty() && !s.corsoDiLaurea.toLowerCase().contains(filtroCdl)) continue;
            for (DataStore.CompetenzaTutor c : s.profiloTutor.competenze) {
                boolean matchCorso = filtroCorso.isEmpty()
                    || c.insegnamento.nome.toLowerCase().contains(filtroCorso)
                    || c.insegnamento.codiceInsegnamento.toLowerCase().contains(filtroCorso);
                boolean matchVoto = c.votoConseguito >= votoMin;

                if (matchCorso && matchVoto) {
                    if (!primo) json.append(",");
                    primo = false;
                    json.append("{")
                        .append("\"nome\":\"").append(escape(s.nome)).append("\",")
                        .append("\"cognome\":\"").append(escape(s.cognome)).append("\",")
                        .append("\"email\":\"").append(escape(s.emailIstituzionale)).append("\",")
                        .append("\"corsoDiLaurea\":\"").append(escape(s.corsoDiLaurea)).append("\",")
                        .append("\"descrizione\":\"").append(escape(s.profiloTutor.descrizioneTutor)).append("\",")
                        .append("\"linkRiunione\":\"").append(escape(s.profiloTutor.linkRiunione)).append("\",")
                        .append("\"insegnamento\":\"").append(escape(c.insegnamento.nome)).append("\",")
                        .append("\"voto\":").append(c.votoConseguito)
                        .append("}");
                }
            }
        }
        json.append("]");
        AuthHandler.inviaRisposta(exchange, 200, json.toString());
    }

    // 2. Restituisce la lista degli appunti caricati
    private void gestisciListaMateriali(HttpExchange exchange) throws IOException {
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < DataStore.materiali.size(); i++) {
            DataStore.MaterialeDidattico m = DataStore.materiali.get(i);
            if (i > 0) json.append(",");
            json.append("{")
                .append("\"id\":\"").append(escape(m.idMateriale)).append("\",")
                .append("\"titolo\":\"").append(escape(m.titolo)).append("\",")
                .append("\"descrizione\":\"").append(escape(m.descrizione)).append("\",")
                .append("\"formato\":\"").append(escape(m.formatoFile)).append("\",")
                .append("\"urlStorage\":\"").append(escape(m.urlStorage)).append("\",")
                .append("\"autore\":\"").append(escape(m.autore.nome + " " + m.autore.cognome)).append("\",")
                .append("\"insegnamento\":\"").append(escape(m.insegnamento.nome)).append("\",")
                .append("\"numDownload\":").append(m.numDownload)
                .append("}");
        }
        json.append("]");
        AuthHandler.inviaRisposta(exchange, 200, json.toString());
    }

    // 3. Salva un nuovo appunto inviato dal sito (con controlli RS-8.1 e RNF-E3)
    private void gestisciNuovoMateriale(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);

        String titolo = DataStore.estraiCampoJson(body, "titolo");
        String descrizione = DataStore.estraiCampoJson(body, "descrizione");
        String formato = DataStore.estraiCampoJson(body, "formato").toUpperCase();
        String urlStorage = DataStore.estraiCampoJson(body, "urlStorage");
        String codiceIns = DataStore.estraiCampoJson(body, "codiceInsegnamento");
        String autoreEmail = DataStore.estraiCampoJson(body, "autoreEmail");
        String licenzaStr = DataStore.estraiCampoJson(body, "licenzaAccettata");

        if (titolo.isEmpty()) {
            AuthHandler.inviaRisposta(exchange, 400, "{\"errore\":\"Il titolo e' obbligatorio\"}");
            return;
        }
        if (!FORMATI_AMMESSI.contains(formato)) {
            AuthHandler.inviaRisposta(exchange, 400, "{\"errore\":\"Formato non ammesso. Usa solo PDF, PNG o JPG.\"}");
            return;
        }
        if (!"true".equalsIgnoreCase(licenzaStr)) {
            AuthHandler.inviaRisposta(exchange, 400, "{\"errore\":\"Devi accettare la licenza Creative Commons (CC BY-NC-SA 4.0).\"}");
            return;
        }

        // Cerca l'insegnamento ufficiale PoliBa
        DataStore.Insegnamento ins = null;
        for (DataStore.Insegnamento i : DataStore.insegnamenti) {
            if (i.codiceInsegnamento.equalsIgnoreCase(codiceIns) || i.nome.equalsIgnoreCase(codiceIns)) {
                ins = i;
                break;
            }
        }
        if (ins == null) {
            AuthHandler.inviaRisposta(exchange, 400, "{\"errore\":\"Insegnamento ufficiale non valido.\"}");
            return;
        }

        // Cerca l'autore reale tramite email (altrimenti usa il primo studente)
        DataStore.Studente autore = DataStore.studenti.get(0);
        for (DataStore.Studente s : DataStore.studenti) {
            if (s.emailIstituzionale.equalsIgnoreCase(autoreEmail)) {
                autore = s;
                break;
            }
        }

        String nuovoId = "MAT-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        DataStore.MaterialeDidattico nuovo = new DataStore.MaterialeDidattico(
            nuovoId,
            titolo,
            descrizione,
            formato,
            urlStorage.isEmpty() ? "file_caricato.pdf" : urlStorage,
            autore,
            ins
        );
        DataStore.materiali.add(nuovo);

        AuthHandler.inviaRisposta(exchange, 201, "{\"messaggio\":\"Materiale caricato\",\"id\":\"" + nuovoId + "\"}");
    }

    private void gestisciDownloadMateriale(HttpExchange exchange) throws IOException {
      String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      String id = DataStore.estraiCampoJson(body, "id");

      for (DataStore.MaterialeDidattico m : DataStore.materiali) {
          if (m.idMateriale.equalsIgnoreCase(id)) {
              m.incrementaDownload();
              AuthHandler.inviaRisposta(exchange, 200, "{\"numDownload\":" + m.numDownload + "}");
              return;
          }
      }
      AuthHandler.inviaRisposta(exchange, 404, "{\"errore\":\"Materiale non trovato\"}");
    }

    // Utility: legge parametri come ?corso=Ingegneria&votoMin=27
    private String estraiParametroQuery(String query, String chiave) {
        if (query == null || query.isEmpty()) return "";
        for (String coppia : query.split("&")) {
            String[] parti = coppia.split("=");
            if (parti.length == 2 && parti[0].equals(chiave)) {
                return java.net.URLDecoder.decode(parti[1], StandardCharsets.UTF_8);
            }
        }
        return "";
    }

    // Utility: evita errori nel JSON se ci sono virgolette, a capo o valori null
    private String escape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "");
    }
}