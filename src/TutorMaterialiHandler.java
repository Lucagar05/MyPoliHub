import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.Set;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.ArrayList;
import java.util.List;

public class TutorMaterialiHandler implements HttpHandler {
    private static final Set<String> FORMATI_AMMESSI = Set.of("PDF", "PNG", "JPG"); 
    private static final List<DataStore.GruppoStudio> gruppi = new ArrayList<>();

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        String method = exchange.getRequestMethod();

        // Gestione Tutor
        if (path.equals("/api/tutor") && method.equals("GET")) {
            gestisciListaTutor(exchange);
            return;
        }

        // Gestione Gruppi studio
        if (path.equals("/api/tutor/gruppi") && method.equals("GET")) {
            gestisciListaGruppi(exchange);
            return;
        }
        if (path.equals("/api/tutor/gruppi") && method.equals("POST")) {
            gestisciNuovoGruppo(exchange);
            return;
        }
        if (path.equals("/api/tutor/gruppi/iscriviti") && method.equals("POST")) {
            gestisciIscrizioneGruppo(exchange);
            return;
        }

        // Gestione Materiali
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
        if (path.equals("/api/materiali/file") && method.equals("GET")) {
            gestisciFileMateriale(exchange);
            return;
        }

        AuthHandler.inviaRisposta(exchange, 404, "{\"errore\":\"Endpoint non trovato\"}");
    }

    // 1. Restituisce la lista dei tutor attivi
    private void gestisciListaTutor(HttpExchange exchange) throws IOException {
        String query = exchange.getRequestURI().getQuery();
        String filtroCorso = estraiParametroQuery(query, "corso").toLowerCase();
        String filtroCdl = estraiParametroQuery(query, "corsoDiLaurea").toLowerCase();
        String votoMinStr = estraiParametroQuery(query, "votoMin");
        int votoMin = 0;
        try {
            if (!votoMinStr.isEmpty())
                votoMin = Integer.parseInt(votoMinStr);
        } catch (NumberFormatException ignored) {
        }

        StringBuilder json = new StringBuilder("[");
        boolean primo = true;

        for (DataStore.Studente s : DataStore.studenti) {
            if (s.profiloTutor == null || !s.profiloTutor.attivo)
                continue;
            if (!filtroCdl.isEmpty() && !s.corsoDiLaurea.toLowerCase().contains(filtroCdl))
                continue;
            for (DataStore.CompetenzaTutor c : s.profiloTutor.competenze) {
                boolean matchCorso = filtroCorso.isEmpty()
                        || c.insegnamento.nome.toLowerCase().contains(filtroCorso)
                        || c.insegnamento.codiceInsegnamento.toLowerCase().contains(filtroCorso);
                boolean matchVoto = c.votoConseguito >= votoMin;

                if (matchCorso && matchVoto) {
                    if (!primo)
                        json.append(",");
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

    // 2. Restituisce la lista di tutti gli appunti pubblicati
    private void gestisciListaMateriali(HttpExchange exchange) throws IOException {
        String query = exchange.getRequestURI().getQuery();
        String filtroTesto = estraiParametroQuery(query, "q").toLowerCase();
        String filtroIns = estraiParametroQuery(query, "insegnamento").toLowerCase();
        String filtroFormato = estraiParametroQuery(query, "formato").toUpperCase();

        StringBuilder json = new StringBuilder("[");
        boolean primo = true;

        for (DataStore.MaterialeDidattico m : DataStore.materiali) {
            boolean matchTesto = filtroTesto.isEmpty()
                    || m.titolo.toLowerCase().contains(filtroTesto)
                    || (m.descrizione != null && m.descrizione.toLowerCase().contains(filtroTesto));
            boolean matchIns = filtroIns.isEmpty()
                    || m.insegnamento.nome.toLowerCase().contains(filtroIns)
                    || m.insegnamento.codiceInsegnamento.toLowerCase().contains(filtroIns);
            boolean matchFormato = filtroFormato.isEmpty()
                    || m.formatoFile.equalsIgnoreCase(filtroFormato);

            if (matchTesto && matchIns && matchFormato) {
                if (!primo)
                    json.append(",");
                primo = false;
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
        }
        json.append("]");
        AuthHandler.inviaRisposta(exchange, 200, json.toString());
    }

    // 3. Salva un nuovo appunto inviato dal sito
    private void gestisciNuovoMateriale(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);

        String titolo = DataStore.estraiCampoJson(body, "titolo");
        String descrizione = DataStore.estraiCampoJson(body, "descrizione");
        String urlStorage = DataStore.estraiCampoJson(body, "urlStorage");
        String fileBase64 = DataStore.estraiCampoJson(body, "fileBase64");
        String codiceIns = DataStore.estraiCampoJson(body, "idCorso");
        String autoreEmail = DataStore.estraiCampoJson(body, "autoreEmail");
        String licenzaStr = DataStore.estraiCampoJson(body, "licenzaAccettata");
        String formato = "";
        int ultimoPunto = urlStorage.lastIndexOf('.');
        if (ultimoPunto != -1 && ultimoPunto < urlStorage.length() - 1) {
            formato = urlStorage.substring(ultimoPunto + 1).toUpperCase();
            if (formato.equals("JPEG")) {
                formato = "JPG";
            }
        }

        if (titolo.isEmpty()) {
            AuthHandler.inviaRisposta(exchange, 400, "{\"errore\":\"Il titolo e' obbligatorio\"}");
            return;
        }
        if (!FORMATI_AMMESSI.contains(formato)) {
            AuthHandler.inviaRisposta(exchange, 400, "{\"errore\":\"Formato non ammesso. Usa solo PDF, PNG o JPG.\"}");
            return;
        }
        if (!"true".equalsIgnoreCase(licenzaStr)) {
            AuthHandler.inviaRisposta(exchange, 400,
                    "{\"errore\":\"Devi accettare la licenza Creative Commons (CC BY-NC-SA 4.0).\"}");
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

        // Cerca l'autore reale tramite email
        DataStore.Studente autore = null;
        for (DataStore.Studente s : DataStore.studenti) {
            if (s.emailIstituzionale.equalsIgnoreCase(autoreEmail)) {
                autore = s;
                break;
            }
        }
        if (autore == null) {
            AuthHandler.inviaRisposta(exchange, 401,
                    "{\"errore\":\"Utente non riconosciuto. Effettua di nuovo il login.\"}");
            return;
        }

        String nuovoId = "MAT-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        String nomeFileSalvare = urlStorage.isEmpty() ? (nuovoId + "." + formato.toLowerCase()) : urlStorage;

        // Salva il file reale su disco dentro la cartella uploads/
        if (!fileBase64.isEmpty()) {
            try {
                byte[] bytes = Base64.getDecoder().decode(fileBase64);
                Path cartella = Path.of("uploads");
                Files.createDirectories(cartella);
                nomeFileSalvare = nuovoId + "_" + nomeFileSalvare.replaceAll("[^a-zA-Z0-9._-]", "_"); // Prefisso
                                                                                                      // univoco +
                                                                                                      // pulizia
                                                                                                      // caratteri
                                                                                                      // speciali per
                                                                                                      // evitare
                                                                                                      // sovrascritture
                                                                                                      // su disco
                Files.write(cartella.resolve(nomeFileSalvare), bytes);
            } catch (IllegalArgumentException e) {
                AuthHandler.inviaRisposta(exchange, 400, "{\"errore\":\"File non valido o corrotto.\"}");
                return;
            }
        }

        DataStore.MaterialeDidattico nuovo = new DataStore.MaterialeDidattico(
                nuovoId,
                titolo,
                descrizione,
                formato,
                nomeFileSalvare,
                autore,
                ins);
        DataStore.materiali.add(nuovo);

        AuthHandler.inviaRisposta(exchange, 201, "{\"messaggio\":\"Materiale caricato\",\"id\":\"" + nuovoId + "\"}");
    }

    // 4. Legge il file fisico da uploads/ e lo invia al browser con il nome
    // originale
    private void gestisciFileMateriale(HttpExchange exchange) throws IOException {
        String id = estraiParametroQuery(exchange.getRequestURI().getQuery(), "id");
        for (DataStore.MaterialeDidattico m : DataStore.materiali) {
            if (m.idMateriale.equalsIgnoreCase(id)) {
                Path filePath = Path.of("uploads").resolve(m.urlStorage);
                if (!Files.exists(filePath)) {
                    AuthHandler.inviaRisposta(exchange, 404, "{\"errore\":\"File non presente sul server\"}");
                    return;
                }
                byte[] bytes = Files.readAllBytes(filePath);
                String nomeOriginale = m.urlStorage.replaceFirst("^MAT-[A-Z0-9]+_", "");
                exchange.getResponseHeaders().set("Content-Disposition",
                        "attachment; filename=\"" + nomeOriginale + "\"");
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
                exchange.getResponseBody().close();
                return;
            }
        }
        AuthHandler.inviaRisposta(exchange, 404, "{\"errore\":\"Materiale non trovato\"}");
    }

    // 5. Incrementa il contatore dei download di un materiale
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

    // 6. Restituisce i gruppi di studio (link visibile SOLO agli iscritti - RS-7.2)
    private void gestisciListaGruppi(HttpExchange exchange) throws IOException {
        String emailUtente = estraiParametroQuery(exchange.getRequestURI().getQuery(), "email");
        StringBuilder json = new StringBuilder("[");

        for (int i = 0; i < gruppi.size(); i++) {
            DataStore.GruppoStudio g = gruppi.get(i);
            if (i > 0)
                json.append(",");

            boolean iscritto = !emailUtente.isEmpty() && g.membri.stream()
                    .anyMatch(m -> m.emailIstituzionale.equalsIgnoreCase(emailUtente));
            String linkVisibile = iscritto ? escape(g.linkRiunione) : "";

            json.append("{")
                    .append("\"id\":\"").append(escape(g.idGruppo)).append("\",")
                    .append("\"titolo\":\"").append(escape(g.titolo)).append("\",")
                    .append("\"descrizione\":\"").append(escape(g.descrizione)).append("\",")
                    .append("\"modalita\":\"").append(g.modalita.name()).append("\",")
                    .append("\"numMembri\":").append(g.membri.size()).append(",")
                    .append("\"maxPartecipanti\":").append(g.maxPartecipanti).append(",")
                    .append("\"iscritto\":").append(iscritto).append(",")
                    .append("\"linkRiunione\":\"").append(linkVisibile).append("\"")
                    .append("}");
        }
        json.append("]");
        AuthHandler.inviaRisposta(exchange, 200, json.toString());
    }

    // 7. Crea un nuovo gruppo di studio (riservato a Tutor)
    private void gestisciNuovoGruppo(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);

        String titolo = DataStore.estraiCampoJson(body, "titolo");
        String descrizione = DataStore.estraiCampoJson(body, "descrizione");
        String insegnamento = DataStore.estraiCampoJson(body, "insegnamento");
        String data = DataStore.estraiCampoJson(body, "data");
        String ora = DataStore.estraiCampoJson(body, "ora");
        String modalitaStr = DataStore.estraiCampoJson(body, "modalita").toUpperCase();
        String linkRiunione = DataStore.estraiCampoJson(body, "linkRiunione");
        String maxStr = DataStore.estraiCampoJson(body, "maxPartecipanti");
        String creatoreEmail = DataStore.estraiCampoJson(body, "creatoreEmail");

        if (titolo.isEmpty() || insegnamento.isEmpty() || data.isEmpty() || ora.isEmpty()) {
            AuthHandler.inviaRisposta(exchange, 400, "{\"errore\":\"Compila titolo, insegnamento, data e ora.\"}");
            return;
        }

        DataStore.Studente creatore = null;
        for (DataStore.Studente s : DataStore.studenti) {
            if (s.emailIstituzionale.equalsIgnoreCase(creatoreEmail)) {
                creatore = s;
                break;
            }
        }
        if (creatore == null) {
            AuthHandler.inviaRisposta(exchange, 401, "{\"errore\":\"Utente non riconosciuto. Effettua il login.\"}");
            return;
        }
        if (creatore.profiloTutor == null || !creatore.profiloTutor.attivo) {
            AuthHandler.inviaRisposta(exchange, 403,
                    "{\"errore\":\"Solo uno Studente Tutor attivo puo' creare un gruppo di studio.\"}");
            return;
        }

        DataStore.ModalitaGruppo modalita;
        try {
            modalita = DataStore.ModalitaGruppo.valueOf(modalitaStr);
        } catch (Exception e) {
            AuthHandler.inviaRisposta(exchange, 400,
                    "{\"errore\":\"Modalita non valida (usa PRESENZA, ONLINE o IBRIDA).\"}");
            return;
        }

        int maxPartecipanti = 10;
        try {
            if (!maxStr.isEmpty())
                maxPartecipanti = Integer.parseInt(maxStr);
        } catch (NumberFormatException ignored) {
        }

        String idGruppo = "GRP-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        String descCompleta = "Insegnamento: " + insegnamento + " | " + data + " alle " + ora
                + (descrizione.isEmpty() ? "" : " - " + descrizione);

        DataStore.GruppoStudio nuovo = new DataStore.GruppoStudio(
                idGruppo, titolo, descCompleta, modalita, linkRiunione, maxPartecipanti);
        if (modalita != DataStore.ModalitaGruppo.PRESENZA) {
            nuovo.generaLinkVirtuale();
        }
        nuovo.aggiungiMembro(creatore);
        gruppi.add(nuovo);

        AuthHandler.inviaRisposta(exchange, 201, "{\"messaggio\":\"Gruppo creato\",\"id\":\"" + idGruppo + "\"}");
    }

    // 8. Iscrive uno studente a un gruppo esistente
    private void gestisciIscrizioneGruppo(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String idGruppo = DataStore.estraiCampoJson(body, "idGruppo");
        String email = DataStore.estraiCampoJson(body, "email");

        DataStore.Studente studente = null;
        for (DataStore.Studente s : DataStore.studenti) {
            if (s.emailIstituzionale.equalsIgnoreCase(email)) {
                studente = s;
                break;
            }
        }
        if (studente == null) {
            AuthHandler.inviaRisposta(exchange, 401, "{\"errore\":\"Utente non riconosciuto.\"}");
            return;
        }

        for (DataStore.GruppoStudio g : gruppi) {
            if (g.idGruppo.equalsIgnoreCase(idGruppo)) {
                if (g.aggiungiMembro(studente)) {
                    AuthHandler.inviaRisposta(exchange, 200, "{\"messaggio\":\"Iscrizione completata\"}");
                } else {
                    AuthHandler.inviaRisposta(exchange, 400, "{\"errore\":\"Gruppo pieno o gia iscritto.\"}");
                }
                return;
            }
        }
        AuthHandler.inviaRisposta(exchange, 404, "{\"errore\":\"Gruppo non trovato.\"}");
    }

    // Utility: legge parametri come ?corso=Ingegneria&votoMin=27
    private String estraiParametroQuery(String query, String chiave) {
        if (query == null || query.isEmpty())
            return "";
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
        if (s == null)
            return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "");
    }
}