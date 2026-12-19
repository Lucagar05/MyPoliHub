import java.time.LocalDate;
import java.time.LocalTime;

public class TestMyPoliHub {
    private static int passati = 0;
    private static int falliti = 0;

    public static void main(String[] args) {
        System.out.println("=== AVVIO TEST AUTOMATICI MyPoliHub ===\n");

        testHashPassword();
        testEstraiCampoJson();
        testProfiloTutor();
        testVincoloCapienzaAula();
        testDisponibilitaSpazio();
        testCheckInENoShow();

        System.out.println("\n=== RISULTATO FINALE ===");
        System.out.println("Test PASSATI: " + passati);
        System.out.println("Test FALLITI: " + falliti);
    }

    private static void check(String nomeTest, boolean condizione) {
        if (condizione) {
            System.out.println("[PASS] " + nomeTest);
            passati++;
        } else {
            System.out.println("[FAIL] " + nomeTest);
            falliti++;
        }
    }

    private static void testHashPassword() {
        String h1 = DataStore.hashPassword("password123");
        String h2 = DataStore.hashPassword("password123");
        String h3 = DataStore.hashPassword("altraPassword");

        check("Hash password deterministico (stesso input -> stesso hash)", h1.equals(h2));
        check("Hash password non in chiaro", !h1.equals("password123"));
        check("Hash password diverso per input diversi", !h1.equals(h3));
    }

    private static void testEstraiCampoJson() {
        String json = "{\"email\":\"l.garrappa@studenti.poliba.it\",\"attivo\":true,\"voto\":28}";
        check("estraiCampoJson legge stringa",
            "l.garrappa@studenti.poliba.it".equals(DataStore.estraiCampoJson(json, "email")));
        check("estraiCampoJson legge booleano",
            "true".equals(DataStore.estraiCampoJson(json, "attivo")));
        check("estraiCampoJson legge numero",
            "28".equals(DataStore.estraiCampoJson(json, "voto")));
        check("estraiCampoJson campo assente restituisce stringa vuota",
            "".equals(DataStore.estraiCampoJson(json, "inesistente")));
    }

    private static void testProfiloTutor() {
        DataStore.Studente s = new DataStore.Studente(
            "T01", "test@studenti.poliba.it", "Test", "User", "000001", "Informatica", "pass"
        );
        s.attivaProfiloTutor("Ripetizioni Java");
        check("Attivazione profilo tutor imposta attivo=true",
            s.profiloTutor != null && s.profiloTutor.attivo);

        DataStore.Insegnamento ins = new DataStore.Insegnamento("ING-INF/05", "Ingegneria del Software", 12, 3);
        s.profiloTutor.competenze.add(new DataStore.CompetenzaTutor(ins, 29, false));
        check("Aggiunta competenza tutor con voto",
            s.profiloTutor.competenze.size() == 1 && s.profiloTutor.competenze.get(0).votoConseguito == 29);

        s.disattivaProfiloTutor();
        check("Disattivazione profilo tutor imposta attivo=false", !s.profiloTutor.attivo);
    }

    private static void testVincoloCapienzaAula() {
        DataStore.Studente s = DataStore.studenti.get(0);
        // AulaDidattica capienza 100, soglia minima 15% -> minimo 15 partecipanti
        DataStore.AulaDidattica aula = new DataStore.AulaDidattica(
            "TEST_A", "Aula Test", "Edificio Test", 100, "Proiettore", 1
        );
        LocalDate oggi = LocalDate.now();

        DataStore.Prenotazione pSottoSoglia = new DataStore.Prenotazione(
            "PT1", oggi, LocalTime.of(9, 0), LocalTime.of(11, 0), 10, s, aula
        );
        DataStore.Prenotazione pValida = new DataStore.Prenotazione(
            "PT2", oggi, LocalTime.of(9, 0), LocalTime.of(11, 0), 20, s, aula
        );
        DataStore.Prenotazione pOltreMax = new DataStore.Prenotazione(
            "PT3", oggi, LocalTime.of(9, 0), LocalTime.of(11, 0), 120, s, aula
        );

        check("AulaDidattica rifiuta prenotazione sotto soglia 15%", !pSottoSoglia.verificaVincoloCapienza());
        check("AulaDidattica accetta prenotazione entro i limiti", pValida.verificaVincoloCapienza());
        check("AulaDidattica rifiuta prenotazione oltre capienza max", !pOltreMax.verificaVincoloCapienza());
    }

    private static void testDisponibilitaSpazio() {
        DataStore.Studente s = DataStore.studenti.get(0);
        DataStore.SalaBiblioteca sala = new DataStore.SalaBiblioteca(
            "TEST_BIB", "Sala Test", "PolyLibrary", 20, 20, 1
        );
        LocalDate data = LocalDate.of(2026, 12, 20);
        DataStore.Prenotazione p = new DataStore.Prenotazione(
            "PT4", data, LocalTime.of(10, 0), LocalTime.of(12, 0), 2, s, sala
        );
        DataStore.prenotazioni.add(p);

        check("Spazio occupato su fascia oraria sovrapposta",
            !sala.isDisponibile(data, LocalTime.of(11, 0), LocalTime.of(13, 0)));
        check("Spazio libero su fascia oraria successiva",
            sala.isDisponibile(data, LocalTime.of(12, 0), LocalTime.of(14, 0)));

        // Pulizia per non sporcare DataStore
        DataStore.prenotazioni.remove(p);
    }

    private static void testCheckInENoShow() {
        DataStore.Studente s = DataStore.studenti.get(0);
        DataStore.SpazioStudio sp = DataStore.spazi.get(0);
        DataStore.Prenotazione p = new DataStore.Prenotazione(
            "PT5", LocalDate.now(), LocalTime.of(14, 0), LocalTime.of(16, 0), 20, s, sp
        );

        check("Check-in riesce su prenotazione CONFERMATA",
            p.registraCheckIn() && p.stato == DataStore.StatoPrenotazione.ATTIVA_CHECKIN);
        check("Secondo check-in viene rifiutato", !p.registraCheckIn());

        p.annullaPerNoShow();
        check("Annullamento No-Show imposta stato ANNULLATA_NOSHOW",
            p.stato == DataStore.StatoPrenotazione.ANNULLATA_NOSHOW);
    }
}

