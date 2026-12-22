import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.*;

public class SpaziHandler implements HttpHandler {

    static class Spazio {
        String id;
        String nome;
        String edificio;
        int capienzaTotale;
        boolean soloTutor;

        Spazio(String id, String nome, String edificio, int capienzaTotale, boolean soloTutor) {
            this.id = id;
            this.nome = nome;
            this.edificio = edificio;
            this.capienzaTotale = capienzaTotale;
            this.soloTutor = soloTutor;
        }
    }

    static class Prenotazione {
        String idPrenotazione;
        String spazioId;
        String nomeSpazio;
        String matricola;
        String data;
        String oraInizio;
        String oraFine;

        Prenotazione(String idPrenotazione, String spazioId, String nomeSpazio, String matricola, String data, String oraInizio, String oraFine) {
            this.idPrenotazione = idPrenotazione;
            this.spazioId = spazioId;
            this.nomeSpazio = nomeSpazio;
            this.matricola = matricola;
            this.data = data;
            this.oraInizio = oraInizio;
            this.oraFine = oraFine;
        }
    }

    private static final Path FILE_PRENOTAZIONI = Paths.get("prenotazioni_spazi.txt");
    private static final List<Spazio> spazi = new ArrayList<>();
    private static final List<Prenotazione> prenotazioni = new ArrayList<>();

    static {
        spazi.add(new Spazio("SP01", "Polilibrary", "Campus Orabona - Piano 3", 108, false));
        spazi.add(new Spazio("SP02", "Biblioteca Brucoli", "Campus Orabona - Piano 2", 40, false));
        spazi.add(new Spazio("SP03", "Sala Lavoro di Gruppo 1", "Campus Orabona", 8, true));
        spazi.add(new Spazio("SP04", "Sala Lavoro di Gruppo 2", "Campus Orabona", 8, true));
        spazi.add(new Spazio("SP05", "Laboratorio Informatica (LABIT)", "Campus Orabona - Piano 2", 30, false));
        spazi.add(new Spazio("SP06", "Laboratorio Informatica (Aula 14)", "Campus Orabona - Piano 2", 30, false));
        caricaPrenotazioniDaFile();
    }

    private static synchronized void salvaPrenotazioniSuFile() {
        List<String> righe = new ArrayList<>();
        for (Prenotazione p : prenotazioni) {
            righe.add(String.join("|",
                p.idPrenotazione.replace("|", ""),
                p.spazioId.replace("|", ""),
                p.nomeSpazio.replace("|", ""),
                p.matricola.replace("|", ""),
                p.data.replace("|", ""),
                p.oraInizio.replace("|", ""),
                p.oraFine.replace("|", "")
            ));
        }
        try {
            Files.write(FILE_PRENOTAZIONI, righe, StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("Errore salvataggio prenotazioni: " + e.getMessage());
        }
    }

    private static synchronized void caricaPrenotazioniDaFile() {
        prenotazioni.clear();
        if (!Files.exists(FILE_PRENOTAZIONI)) return;
        try {
            List<String> righe = Files.readAllLines(FILE_PRENOTAZIONI, StandardCharsets.UTF_8);
            for (String riga : righe) {
                if (riga.isBlank()) continue;
                String[] parts = riga.split("\\|", -1);
                if (parts.length == 7) {
                    prenotazioni.add(new Prenotazione(
                        parts[0], parts[1], parts[2], parts[3], parts[4], parts[5], parts[6]
                    ));
                }
            }
        } catch (IOException e) {
            System.err.println("Errore lettura prenotazioni: " + e.getMessage());
        }
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String query = exchange.getRequestURI().getQuery();

        if ("GET".equalsIgnoreCase(method)) {
            String matricola = estraiParametroQuery(query, "matricola");
            String data = estraiParametroQuery(query, "data");
            String oraInizio = estraiParametroQuery(query, "oraInizio");
            String oraFine = estraiParametroQuery(query, "oraFine");

            if (data == null || data.isBlank()) {
                data = LocalDate.now().toString();
            }
            if (oraInizio == null || oraInizio.isBlank()) {
                oraInizio = "09:00";
            }
            if (oraFine == null || oraFine.isBlank()) {
                oraFine = "11:00";
            }
            sendJson(exchange, 200, costruisciJsonStato(matricola, data, oraInizio, oraFine));

        } else if ("POST".equalsIgnoreCase(method)) {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            Map<String, String> params = parseForm(body);
            String action = params.getOrDefault("action", "prenota");

            if ("cancella".equalsIgnoreCase(action)) {
                String idPren = params.get("idPrenotazione");
                boolean rimossa = false;
                synchronized (SpaziHandler.class) {
                    Iterator<Prenotazione> it = prenotazioni.iterator();
                    while (it.hasNext()) {
                        Prenotazione p = it.next();
                        if (p.idPrenotazione.equals(idPren)) {
                            it.remove();
                            rimossa = true;
                            break;
                        }
                    }
                    if (rimossa) {
                        salvaPrenotazioniSuFile();
                    }
                }
                if (rimossa) {
                    sendJson(exchange, 200, "{\"ok\":true,\"messaggio\":\"Prenotazione annullata con successo.\"}");
                } else {
                    sendJson(exchange, 404, "{\"ok\":false,\"messaggio\":\"Prenotazione non trovata.\"}");
                }
            } else {
                String spazioId = params.get("spazioId");
                String matricola = params.get("matricola");
                String ruolo = params.getOrDefault("ruolo", "studente").trim();
                String data = params.get("data");
                String oraInizio = params.get("oraInizio");
                String oraFine = params.get("oraFine");

                if (spazioId == null || matricola == null || data == null || oraInizio == null || oraFine == null || data.isBlank()) {
                    sendJson(exchange, 400, "{\"ok\":false,\"messaggio\":\"Compila tutti i campi obbligatori.\"}");
                    return;
                }

                Spazio target = trovaSpazio(spazioId);
                if (target == null) {
                    sendJson(exchange, 404, "{\"ok\":false,\"messaggio\":\"Spazio non valido.\"}");
                    return;
                }

                boolean isTutor = "tutor".equalsIgnoreCase(ruolo);
                if (target.soloTutor && !isTutor) {
                    sendJson(exchange, 403, "{\"ok\":false,\"messaggio\":\"Accesso negato: " + escape(target.nome) + " può essere prenotata esclusivamente da un account Tutor.\"}");
                    return;
                }

                LocalDate parsedDate;
                try {
                    parsedDate = LocalDate.parse(data);
                } catch (Exception e) {
                    sendJson(exchange, 400, "{\"ok\":false,\"messaggio\":\"Data non valida.\"}");
                    return;
                }

                // Controllo finestra massima di prenotazione: da oggi fino a massimo 2 giorni in avanti
                LocalDate oggi = LocalDate.now();
                LocalDate maxDataPrenotabile = oggi.plusDays(2);
                if (parsedDate.isBefore(oggi)) {
                    sendJson(exchange, 400, "{\"ok\":false,\"messaggio\":\"Non è possibile prenotare per una data passata.\"}");
                    return;
                }
                if (parsedDate.isAfter(maxDataPrenotabile)) {
                    sendJson(exchange, 400, "{\"ok\":false,\"messaggio\":\"È possibile prenotare con al massimo 2 giorni di anticipo (fino al " + maxDataPrenotabile + ").\"}");
                    return;
                }

                String motivoChiusura = getMotivoChiusura(parsedDate);
                if (motivoChiusura != null) {
                    sendJson(exchange, 400, "{\"ok\":false,\"messaggio\":\"" + escape(motivoChiusura) + "\"}");
                    return;
                }

                boolean isMezzaGiornata = isMezzaGiornata(parsedDate);
                int minInizio = toMinuti(oraInizio);
                int minFine = toMinuti(oraFine);
                int chiusura = isMezzaGiornata ? 780 : 1260;

                if (minInizio < 540 || minFine > chiusura || minFine <= minInizio) {
                    String msgOrario = isMezzaGiornata
                        ? "In questa giornata (Sabato o 31 Dicembre) è possibile prenotare solo dalle 09:00 alle 13:00."
                        : "Orario non valido (apertura 09:00 - 21:00).";
                    sendJson(exchange, 400, "{\"ok\":false,\"messaggio\":\"" + msgOrario + "\"}");
                    return;
                }

                int durata = minFine - minInizio;
                if (durata < 60 || durata > 240) {
                    sendJson(exchange, 400, "{\"ok\":false,\"messaggio\":\"La prenotazione deve avere una durata minima di 1 ora e massima di 4 ore.\"}");
                    return;
                }

                synchronized (SpaziHandler.class) {
                    if (calcolaPostiLiberi(target, data, oraInizio, oraFine) <= 0) {
                        String msgOccupato = target.soloTutor
                            ? escape(target.nome) + " risulta già occupata nella fascia " + oraInizio + " - " + oraFine + "!"
                            : "Spazio al completo nella fascia " + oraInizio + " - " + oraFine + "! Prova un altro orario o un'altra aula.";
                        sendJson(exchange, 409, "{\"ok\":false,\"messaggio\":\"" + msgOccupato + "\"}");
                        return;
                    }

                    for (Prenotazione p : prenotazioni) {
                        if (p.matricola.equals(matricola) && p.data.equals(data)) {
                            int pInizio = toMinuti(p.oraInizio);
                            int pFine = toMinuti(p.oraFine);
                            if (minInizio < pFine && minFine > pInizio) {
                                sendJson(exchange, 409, "{\"ok\":false,\"messaggio\":\"Hai già una prenotazione che si sovrappone a questo orario (" + p.oraInizio + " - " + p.oraFine + ").\"}");
                                return;
                            }
                        }
                    }

                    String nuovoId = "PR-" + System.currentTimeMillis();
                    prenotazioni.add(new Prenotazione(nuovoId, target.id, target.nome, matricola, data, oraInizio, oraFine));
                    salvaPrenotazioniSuFile();
                }

                String msgConferma = target.soloTutor
                    ? escape(target.nome) + " prenotata dalle " + oraInizio + " alle " + oraFine + "."
                    : "Postazione prenotata dalle " + oraInizio + " alle " + oraFine + ".";

                sendJson(exchange, 200, "{\"ok\":true,\"messaggio\":\"" + msgConferma + "\"}");
            }
        } else {
            sendJson(exchange, 405, "{\"ok\":false,\"messaggio\":\"Metodo non consentito\"}");
        }
    }

    private boolean isMezzaGiornata(LocalDate date) {
        return date.getDayOfWeek() == DayOfWeek.SATURDAY
            || (date.getMonthValue() == 12 && date.getDayOfMonth() == 31);
    }

    private String getMotivoChiusura(LocalDate date) {
        if (date.getDayOfWeek() == DayOfWeek.SUNDAY) {
            return "La domenica la biblioteca, i laboratori e le aule studio sono chiuse.";
        }
        int m = date.getMonthValue();
        int d = date.getDayOfMonth();

        String nomeFesta = null;
        if (m == 1 && d == 1) nomeFesta = "Capodanno (1 Gennaio)";
        else if (m == 1 && d == 6) nomeFesta = "Epifania (6 Gennaio)";
        else if (m == 4 && d == 25) nomeFesta = "Festa della Liberazione (25 Aprile)";
        else if (m == 5 && d == 1) nomeFesta = "Festa dei Lavoratori (1 Maggio)";
        else if (m == 5 && d == 8) nomeFesta = "San Nicola - Festa Patronale di Bari (8 Maggio)";
        else if (m == 6 && d == 2) nomeFesta = "Festa della Repubblica (2 Giugno)";
        else if (m == 8 && d == 15) nomeFesta = "Ferragosto (15 Agosto)";
        else if (m == 11 && d == 1) nomeFesta = "Ognissanti (1 Novembre)";
        else if (m == 12 && d == 8) nomeFesta = "Immacolata Concezione (8 Dicembre)";
        else if (m == 12 && d == 24) nomeFesta = "Vigilia di Natale (24 Dicembre)";
        else if (m == 12 && d == 25) nomeFesta = "Natale (25 Dicembre)";
        else if (m == 12 && d == 26) nomeFesta = "Santo Stefano (26 Dicembre)";
        else {
            LocalDate pasqua = calcolaPasqua(date.getYear());
            if (date.equals(pasqua)) nomeFesta = "Pasqua";
            else if (date.equals(pasqua.plusDays(1))) nomeFesta = "Lunedì dell'Angelo (Pasquetta)";
        }

        if (nomeFesta != null) {
            return "Giorno festivo (" + nomeFesta + "): la biblioteca, i laboratori e le aule studio sono chiuse.";
        }
        return null;
    }

    private LocalDate calcolaPasqua(int year) {
        int a = year % 19;
        int b = year / 100;
        int c = year % 100;
        int d = b / 4;
        int e = b % 4;
        int f = (b + 8) / 25;
        int g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4;
        int k = c % 4;
        int l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int month = (h + l - 7 * m + 114) / 31;
        int day = ((h + l - 7 * m + 114) % 31) + 1;
        return LocalDate.of(year, month, day);
    }

    // Calcolo deterministico identico tra Java e JavaScript
    private int calcolaPostiLiberiSlot(Spazio s, LocalDate date, String dataStr, int slotMin) {
        if (s.soloTutor) {
            for (Prenotazione p : prenotazioni) {
                if (p.spazioId.equals(s.id) && p.data.equals(dataStr)) {
                    int pInizio = toMinuti(p.oraInizio);
                    int pFine = toMinuti(p.oraFine);
                    if (slotMin >= pInizio && slotMin < pFine) {
                        return 0;
                    }
                }
            }
            return 1;
        }

        int idNum = 0;
        for (int i = 0; i < s.id.length(); i++) {
            idNum += s.id.charAt(i) * (i + 1);
        }
        long epochDay = date.toEpochDay();
        long seed = Math.abs(epochDay * 37L + idNum * 13L + (slotMin / 30) * 7L);

        // Occupazione base realistica tra il 15% e il 65% della capienza (mai 100% bloccata a priori)
        int percOccupata = 15 + (int) (seed % 51);
        int ora = slotMin / 60;
        if ((ora >= 10 && ora <= 12) || (ora >= 15 && ora <= 17)) {
            percOccupata = Math.min(80, percOccupata + 12);
        }

        int occupatiBase = (int) Math.round(s.capienzaTotale * (percOccupata / 100.0));

        int prenotazioniSlot = 0;
        for (Prenotazione p : prenotazioni) {
            if (p.spazioId.equals(s.id) && p.data.equals(dataStr)) {
                int pInizio = toMinuti(p.oraInizio);
                int pFine = toMinuti(p.oraFine);
                if (slotMin >= pInizio && slotMin < pFine) {
                    prenotazioniSlot++;
                }
            }
        }

        return Math.max(0, s.capienzaTotale - occupatiBase - prenotazioniSlot);
    }

    private int calcolaPostiLiberi(Spazio s, String dataStr, String oraInizio, String oraFine) {
        LocalDate date;
        try {
            date = LocalDate.parse(dataStr);
        } catch (Exception e) {
            date = LocalDate.now();
        }

        if (getMotivoChiusura(date) != null) {
            return 0;
        }

        int minInizio = toMinuti(oraInizio);
        int minFine = toMinuti(oraFine);
        if (minInizio < 0 || minFine <= minInizio) {
            minInizio = 540;
            minFine = 660;
        }

        int minLiberi = s.soloTutor ? 1 : s.capienzaTotale;
        for (int t = minInizio; t < minFine; t += 30) {
            int liberiSlot = calcolaPostiLiberiSlot(s, date, dataStr, t);
            if (liberiSlot < minLiberi) {
                minLiberi = liberiSlot;
            }
        }
        return minLiberi;
    }

    private int toMinuti(String hhmm) {
        try {
            String[] parts = hhmm.split(":");
            return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
        } catch (Exception e) {
            return -1;
        }
    }

    private Spazio trovaSpazio(String id) {
        for (Spazio s : spazi) {
            if (s.id.equals(id)) return s;
        }
        return null;
    }

    private synchronized String costruisciJsonStato(String matricola, String data, String oraInizio, String oraFine) {
        String motivoChiusura = null;
        try {
            motivoChiusura = getMotivoChiusura(LocalDate.parse(data));
        } catch (Exception ignored) {}

        boolean chiuso = (motivoChiusura != null);

        StringBuilder sb = new StringBuilder();
        sb.append("{\"chiuso\":").append(chiuso)
          .append(",\"motivoChiusura\":\"").append(escape(motivoChiusura))
          .append("\",\"spazi\":[");

        for (int i = 0; i < spazi.size(); i++) {
            Spazio s = spazi.get(i);
            if (i > 0) sb.append(",");
            int liberi = calcolaPostiLiberi(s, data, oraInizio, oraFine);
            sb.append(String.format(
                "{\"id\":\"%s\",\"nome\":\"%s\",\"edificio\":\"%s\",\"capienzaTotale\":%d,\"postiLiberi\":%d,\"soloTutor\":%b}",
                escape(s.id), escape(s.nome), escape(s.edificio), s.capienzaTotale, liberi, s.soloTutor
            ));
        }
        sb.append("],\"prenotazioni\":[");
        boolean first = true;
        for (Prenotazione p : prenotazioni) {
            if (matricola == null || matricola.isBlank() || p.matricola.equals(matricola)) {
                if (!first) sb.append(",");
                first = false;
                sb.append(String.format(
                    "{\"idPrenotazione\":\"%s\",\"spazioId\":\"%s\",\"nomeSpazio\":\"%s\",\"data\":\"%s\",\"oraInizio\":\"%s\",\"oraFine\":\"%s\"}",
                    escape(p.idPrenotazione), escape(p.spazioId), escape(p.nomeSpazio), escape(p.data), escape(p.oraInizio), escape(p.oraFine)
                ));
            }
        }
        sb.append("],\"prenotazioniSaleTutor\":[");
        boolean firstSala = true;
        for (Prenotazione p : prenotazioni) {
            Spazio sp = trovaSpazio(p.spazioId);
            if (sp != null && sp.soloTutor) {
                if (!firstSala) sb.append(",");
                firstSala = false;
                sb.append(String.format(
                    "{\"spazioId\":\"%s\",\"data\":\"%s\",\"oraInizio\":\"%s\",\"oraFine\":\"%s\"}",
                    escape(p.spazioId), escape(p.data), escape(p.oraInizio), escape(p.oraFine)
                ));
            }
        }
        sb.append("]}");
        return sb.toString();
    }

    private Map<String, String> parseForm(String body) {
        Map<String, String> map = new HashMap<>();
        if (body == null || body.isEmpty()) return map;
        for (String pair : body.split("&")) {
            String[] kv = pair.split("=", 2);
            if (kv.length == 2) {
                map.put(
                    java.net.URLDecoder.decode(kv[0], StandardCharsets.UTF_8),
                    java.net.URLDecoder.decode(kv[1], StandardCharsets.UTF_8)
                );
            }
        }
        return map;
    }

    private String estraiParametroQuery(String query, String key) {
        if (query == null) return "";
        Map<String, String> map = parseForm(query);
        return map.getOrDefault(key, "");
    }

    private String escape(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}