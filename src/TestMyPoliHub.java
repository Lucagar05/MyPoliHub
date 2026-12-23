import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;

public class TestMyPoliHub {
    private static int pass = 0;
    private static int fail = 0;
    private static HttpServer server;
    private static HttpClient client;
    private static String baseUrl;

    public static void main(String[] args) throws Exception {
        avviaServerTest();
        try {
            System.out.println("=== TEST SUITE MYPOLIHUB ===\n");

            testDataStore();
            testAuthHandler();
            testSpaziHandler();
            testTutorMaterialiHandler();
            testAdminHandler();

            System.out.println("\n============================");
            System.out.printf("RISULTATO FINALE: %d PASS | %d FAIL | Totale: %d%n", pass, fail, pass + fail);
            if (fail > 0) {
                System.exit(1);
            }
        } finally {
            server.stop(0);
        }
    }

    private static void avviaServerTest() throws IOException {
        // Usa porta 0 per assegnazione automatica libera dal sistema operativo
        server = HttpServer.create(new InetSocketAddress(0), 0);
        int port = server.getAddress().getPort();
        baseUrl = "http://localhost:" + port;

        AuthHandler auth = new AuthHandler();
        server.createContext("/api/login", auth);
        server.createContext("/api/register", auth);
        server.createContext("/api/profilo", auth);
        server.createContext("/api/profilo/tutor", auth);
        server.createContext("/api/spazi", new SpaziHandler());

        TutorMaterialiHandler tm = new TutorMaterialiHandler();
        server.createContext("/api/tutor", tm);
        server.createContext("/api/materiali", tm);

        server.createContext("/api/admin", new AdminHandler());
        server.start();

        client = HttpClient.newHttpClient();
    }

    // ---------------------------------------------------------
    // 1. TEST UNITARI SU DATASTORE
    // ---------------------------------------------------------
    private static void testDataStore() {
        System.out.println("--- 1. Test Unitari DataStore ---");

        String hash1 = DataStore.hashPassword("password123");
        String hash2 = DataStore.hashPassword("password123");
        assertTrue("Hash SHA-256 deterministico e non in chiaro", hash1.equals(hash2) && !hash1.equals("password123"));

        String json = "{\"email\":\"test@poliba.it\",\"voto\":30}";
        assertEquals("Estrazione stringa da JSON", "test@poliba.it", DataStore.estraiCampoJson(json, "email"));
        assertEquals("Estrazione numero da JSON", "30", DataStore.estraiCampoJson(json, "voto"));

        DataStore.Studente s = DataStore.studenti.get(0);
        DataStore.AulaDidattica aula = new DataStore.AulaDidattica("T1", "Aula Test", "Ed. Test", 100, "Proiettore", 1);
        DataStore.Prenotazione pFail = new DataStore.Prenotazione("PT1", LocalDate.now(), LocalTime.of(9, 0), LocalTime.of(11, 0), 10, s, aula);
        DataStore.Prenotazione pOk = new DataStore.Prenotazione("PT2", LocalDate.now(), LocalTime.of(9, 0), LocalTime.of(11, 0), 20, s, aula);
        assertTrue("Vincolo capienza aula didattica < 15% respinto", !pFail.verificaVincoloCapienza());
        assertTrue("Vincolo capienza aula didattica >= 15% accettato", pOk.verificaVincoloCapienza());

        assertTrue("Check-in su prenotazione confermata", pOk.registraCheckIn() && pOk.stato == DataStore.StatoPrenotazione.ATTIVA_CHECKIN);
        pOk.annullaPerNoShow();
        assertTrue("Annullamento per No-Show", pOk.stato == DataStore.StatoPrenotazione.ANNULLATA_NOSHOW);

        DataStore.GruppoStudio g = new DataStore.GruppoStudio("G1", "Gruppo Test", "Desc", DataStore.ModalitaGruppo.ONLINE, "", 1);
        assertTrue("Generazione link virtuale gruppo", g.generaLinkVirtuale().startsWith("https://teams.microsoft.com/"));
        assertTrue("Aggiunta primo membro al gruppo", g.aggiungiMembro(s));
        assertTrue("Rifiuto superamento maxPartecipanti", !g.aggiungiMembro(DataStore.studenti.get(1)));
    }

    // ---------------------------------------------------------
    // 2. TEST AUTH HANDLER
    // ---------------------------------------------------------
    private static void testAuthHandler() throws Exception {
        System.out.println("\n--- 2. Test AuthHandler ---");

        HttpResponse<String> r1 = postJson("/api/login", "{\"email\":\"l.garrappa@studenti.poliba.it\",\"password\":\"password123\"}");
        assertTrue("Login studente demo (200 + ruolo STUDENTE)", r1.statusCode() == 200 && r1.body().contains("\"ruolo\":\"STUDENTE\""));

        HttpResponse<String> r2 = postJson("/api/login", "{\"email\":\"segreteria@poliba.it\",\"password\":\"admin123\"}");
        assertTrue("Login segreteria admin (200 + ruolo ADMIN)", r2.statusCode() == 200 && r2.body().contains("\"ruolo\":\"ADMIN\""));

        HttpResponse<String> r3 = postJson("/api/login", "{\"email\":\"l.garrappa@studenti.poliba.it\",\"password\":\"sbagliata\"}");
        assertEquals("Login password errata (401)", 401, r3.statusCode());

        HttpResponse<String> r4 = postJson("/api/login", "{\"email\":\"utente@gmail.com\",\"password\":\"password123\"}");
        assertEquals("Login email non istituzionale (401)", 401, r4.statusCode());

        HttpResponse<String> r5 = postJson("/api/register", "{\"nome\":\"Anna\",\"cognome\":\"Verdi\",\"matricola\":\"800111\",\"corsoDiLaurea\":\"Ingegneria Informatica\",\"email\":\"a.verdi@studenti.poliba.it\",\"password\":\"anna123\"}");
        assertEquals("Registrazione nuovo studente (201)", 201, r5.statusCode());

        HttpResponse<String> r6 = postJson("/api/register", "{\"nome\":\"Anna\",\"cognome\":\"Verdi\",\"matricola\":\"800111\",\"corsoDiLaurea\":\"Ingegneria Informatica\",\"email\":\"a.verdi@studenti.poliba.it\",\"password\":\"anna123\"}");
        assertEquals("Registrazione email duplicata (409)", 409, r6.statusCode());

        HttpResponse<String> r7 = postJson("/api/profilo", "{\"idUtente\":\"U04\",\"nome\":\"Anna Maria\",\"cognome\":\"Verdi\",\"corsoDiLaurea\":\"Ingegneria Gestionale\"}");
        assertTrue("Aggiornamento profilo studente (200)", r7.statusCode() == 200 && r7.body().contains("Anna Maria"));

        HttpResponse<String> r8 = postJson("/api/profilo/tutor", "{\"idUtente\":\"U04\",\"attivo\":true,\"descrizione\":\"Aiuto su Java\",\"competenze\":\"Controllo Digitale:29\"}");
        assertTrue("Attivazione profilo tutor con competenza (200)", r8.statusCode() == 200 && r8.body().contains("\"tutorAttivo\":true"));
    }

    // ---------------------------------------------------------
    // 3. TEST SPAZI HANDLER
    // ---------------------------------------------------------
    private static void testSpaziHandler() throws Exception {
        System.out.println("\n--- 3. Test SpaziHandler ---");

        String dataFeriale = trovaProssimoGiornoFeriale();
        String dataDomenica = trovaProssimaDomenica();

        HttpResponse<String> g1 = get("/api/spazi?matricola=595627&data=" + dataFeriale + "&oraInizio=09:00&oraFine=11:00");
        assertTrue("GET lista spazi (200)", g1.statusCode() == 200 && g1.body().contains("Polilibrary"));

        HttpResponse<String> pTutorDeny = postForm("/api/spazi", "action=prenota&spazioId=SP03&matricola=595627&ruolo=studente&data=" + dataFeriale + "&oraInizio=09:00&oraFine=11:00&numPartecipanti=10");
        assertEquals("Blocco prenotazione sala soloTutor a studente (403)", 403, pTutorDeny.statusCode());

        HttpResponse<String> pTutorMin = postForm("/api/spazi", "action=prenota&spazioId=SP03&matricola=765432&ruolo=tutor&data=" + dataFeriale + "&oraInizio=09:00&oraFine=11:00&numPartecipanti=2");
        assertEquals("Blocco aula grande con < 15% partecipanti (400)", 400, pTutorMin.statusCode());

        HttpResponse<String> pTutorOk = postForm("/api/spazi", "action=prenota&spazioId=SP03&matricola=765432&ruolo=tutor&data=" + dataFeriale + "&oraInizio=09:00&oraFine=11:00&numPartecipanti=10");
        assertEquals("Prenotazione sala soloTutor da tutor valida (200)", 200, pTutorOk.statusCode());

        HttpResponse<String> pOverlap = postForm("/api/spazi", "action=prenota&spazioId=SP03&matricola=765432&ruolo=tutor&data=" + dataFeriale + "&oraInizio=10:00&oraFine=12:00&numPartecipanti=10");
        assertEquals("Blocco prenotazione sovrapposta/occupata (409)", 409, pOverlap.statusCode());

        HttpResponse<String> pDom = postForm("/api/spazi", "action=prenota&spazioId=SP01&matricola=595627&ruolo=studente&data=" + dataDomenica + "&oraInizio=09:00&oraFine=11:00");
        assertEquals("Blocco prenotazione di domenica (400)", 400, pDom.statusCode());

        HttpResponse<String> pDurata = postForm("/api/spazi", "action=prenota&spazioId=SP01&matricola=595627&ruolo=studente&data=" + dataFeriale + "&oraInizio=09:00&oraFine=15:00");
        assertEquals("Blocco durata > 4 ore (400)", 400, pDurata.statusCode());
    }

    // ---------------------------------------------------------
    // 4. TEST TUTOR MATERIALI HANDLER
    // ---------------------------------------------------------
    private static void testTutorMaterialiHandler() throws Exception {
        System.out.println("\n--- 4. Test TutorMaterialiHandler ---");

        HttpResponse<String> t1 = get("/api/tutor?corso=Ingegneria&votoMin=27");
        assertTrue("GET ricerca tutor con filtro voto (200)", t1.statusCode() == 200 && t1.body().contains("Mario"));

        HttpResponse<String> gDeny = postJson("/api/tutor/gruppi", "{\"titolo\":\"Gruppo No\",\"insegnamento\":\"IngSw\",\"data\":\"2026-12-28\",\"ora\":\"15:00\",\"modalita\":\"ONLINE\",\"creatoreEmail\":\"l.garrappa@studenti.poliba.it\"}");
        assertEquals("Creazione gruppo vietata a non-tutor (403)", 403, gDeny.statusCode());

        HttpResponse<String> gOk = postJson("/api/tutor/gruppi", "{\"titolo\":\"Ripasso UML\",\"insegnamento\":\"Ingegneria del Software\",\"data\":\"2026-12-28\",\"ora\":\"15:00\",\"modalita\":\"ONLINE\",\"maxPartecipanti\":\"5\",\"creatoreEmail\":\"m.rossi@studenti.poliba.it\"}");
        assertEquals("Creazione gruppo da parte di un tutor (201)", 201, gOk.statusCode());
        String idGruppo = DataStore.estraiCampoJson(gOk.body(), "id");

        HttpResponse<String> gJoin = postJson("/api/tutor/gruppi/iscriviti", "{\"idGruppo\":\"" + idGruppo + "\",\"email\":\"l.garrappa@studenti.poliba.it\"}");
        assertEquals("Iscrizione studente a gruppo di studio (200)", 200, gJoin.statusCode());

        HttpResponse<String> cOpen = postJson("/api/tutor/chat/canali", "{\"emailMittente\":\"l.garrappa@studenti.poliba.it\",\"emailDestinatario\":\"m.rossi@studenti.poliba.it\"}");
        assertEquals("Apertura chat diretta 1-a-1 (201)", 201, cOpen.statusCode());
        String idCanale = DataStore.estraiCampoJson(cOpen.body(), "idCanale");

        HttpResponse<String> cMsg = postJson("/api/tutor/chat/messaggi", "{\"idCanale\":\"" + idCanale + "\",\"mittenteEmail\":\"l.garrappa@studenti.poliba.it\",\"testo\":\"Ciao Mario!\"}");
        assertEquals("Invio messaggio in chat (201)", 201, cMsg.statusCode());

        HttpResponse<String> mNoLic = postJson("/api/materiali", "{\"titolo\":\"Appunti Test\",\"urlStorage\":\"test.pdf\",\"idCorso\":\"ING-INF/05\",\"autoreEmail\":\"l.garrappa@studenti.poliba.it\",\"licenzaAccettata\":\"false\"}");
        assertEquals("Rifiuto materiale senza licenza CC (400)", 400, mNoLic.statusCode());

        HttpResponse<String> mOk = postJson("/api/materiali", "{\"titolo\":\"Appunti Test\",\"descrizione\":\"Test\",\"urlStorage\":\"test.pdf\",\"idCorso\":\"ING-INF/05\",\"autoreEmail\":\"l.garrappa@studenti.poliba.it\",\"licenzaAccettata\":\"true\"}");
        assertEquals("Caricamento materiale valido (201)", 201, mOk.statusCode());

        HttpResponse<String> mDl = postJson("/api/materiali/download", "{\"id\":\"MAT01\"}");
        assertTrue("Incremento download materiale (200)", mDl.statusCode() == 200 && mDl.body().contains("\"numDownload\":1"));
    }

    // ---------------------------------------------------------
    // 5. TEST ADMIN HANDLER (SEGRETERIA)
    // ---------------------------------------------------------
    private static void testAdminHandler() throws Exception {
        System.out.println("\n--- 5. Test AdminHandler ---");

        HttpResponse<String> aTutor = get("/api/admin/tutor");
        assertTrue("GET lista tutor per segreteria (200)", aTutor.statusCode() == 200 && aTutor.body().contains("Controllo Digitale"));

        HttpResponse<String> aVer = postJson("/api/admin/tutor/verifica", "{\"idUtente\":\"U04\",\"insegnamento\":\"Controllo Digitale\",\"verificato\":true}");
        assertEquals("Verifica voto tutor da segreteria (200)", 200, aVer.statusCode());

        HttpResponse<String> aPren = get("/api/admin/prenotazioni");
        assertTrue("GET tutte le prenotazioni (200)", aPren.statusCode() == 200 && aPren.body().contains("PR-1001"));

        HttpResponse<String> aRep = get("/api/admin/report");
        assertTrue("GET report occupazione segreteria (200)", aRep.statusCode() == 200 && aRep.body().contains("Report"));

        HttpResponse<String> aDel = postJson("/api/admin/prenotazioni/cancella", "{\"idPrenotazione\":\"PR-1001\"}");
        assertEquals("Cancellazione prenotazione da segreteria (200)", 200, aDel.statusCode());

        HttpResponse<String> aDel404 = postJson("/api/admin/prenotazioni/cancella", "{\"idPrenotazione\":\"PR-9999\"}");
        assertEquals("Cancellazione prenotazione inesistente (404)", 404, aDel404.statusCode());
    }

    // --- HELPER HTTP E ASSERT ---
    private static HttpResponse<String> get(String path) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create(baseUrl + path))
            .GET()
            .build();
        return client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static HttpResponse<String> postJson(String path, String json) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create(baseUrl + path))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
            .build();
        return client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static HttpResponse<String> postForm(String path, String form) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create(baseUrl + path))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8))
            .build();
        return client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static String trovaProssimoGiornoFeriale() {
        LocalDate d = LocalDate.now().plusDays(1);
        while (d.getDayOfWeek() == DayOfWeek.SUNDAY || d.getDayOfWeek() == DayOfWeek.SATURDAY
                || (d.getMonthValue() == 12 && (d.getDayOfMonth() == 24 || d.getDayOfMonth() == 25 || d.getDayOfMonth() == 26 || d.getDayOfMonth() == 31))
                || (d.getMonthValue() == 1 && (d.getDayOfMonth() == 1 || d.getDayOfMonth() == 6))) {
            d = d.plusDays(1);
        }
        return d.toString();
    }

    private static String trovaProssimaDomenica() {
        LocalDate d = LocalDate.now();
        while (d.getDayOfWeek() != DayOfWeek.SUNDAY) {
            d = d.plusDays(1);
        }
        return d.toString();
    }

    private static void assertTrue(String nome, boolean condizione) {
        if (condizione) {
            pass++;
            System.out.println("[PASS] " + nome);
        } else {
            fail++;
            System.out.println("[FAIL] " + nome);
        }
    }

    private static void assertEquals(String nome, Object atteso, Object ottenuto) {
        if ((atteso == null && ottenuto == null) || (atteso != null && atteso.equals(ottenuto))) {
            pass++;
            System.out.println("[PASS] " + nome);
        } else {
            fail++;
            System.out.println("[FAIL] " + nome + " (atteso: " + atteso + ", ottenuto: " + ottenuto + ")");
        }
    }
}



