import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;

public class DataStore {

    public enum StatoPrenotazione{
        CONFERMATA, ATTIVA_CHECKIN, ANNULLATA_NOSHOW, COMPLETATA
    }

    public enum ModalitaGruppo{
        PRESENZA, ONLINE, IBRIDA
    }

    public static abstract class Utente {
        public String idUtente;
        public String emailIstituzionale;
        public String nome;
        public String cognome;
        public String passwordHash; // Hash della password per sicurezza
        public LocalDateTime dataDiRegistrazione;

        public Utente(String idUtente, String emailIstituzionale, String nome, String cognome, String passwordInChiaro) {
            this.idUtente = idUtente;
            this.emailIstituzionale = emailIstituzionale;
            this.nome = nome;
            this.cognome = cognome;
            this.passwordHash = hashPassword(passwordInChiaro);
            this.dataDiRegistrazione = LocalDateTime.now();
        }

        public void aggiornaProfilo(String nome, String cognome) {
            this.nome = nome;
            this.cognome = cognome;
        }
    }

    public static class Studente extends Utente {
        public String matricola;
        public String corsoDiLaurea;
        public ProfiloTutor profiloTutor;

        public Studente(String idUtente, String emailIstituzionale, String nome, String cognome, String matricola, String corsoDiLaurea, String password) {
            super(idUtente, emailIstituzionale, nome, cognome, password);
            this.matricola = matricola;
            this.corsoDiLaurea = corsoDiLaurea;
        }

        public void attivaProfiloTutor(String descrizione) {
            if (this.profiloTutor == null) {
                this.profiloTutor = new ProfiloTutor(descrizione, true);
            } else {
                this.profiloTutor.descrizioneTutor = descrizione;
                this.profiloTutor.attivo = true;
            }
        }

        public void disattivaProfiloTutor() {
            if (this.profiloTutor != null) {
                this.profiloTutor.attivo = false;
            }
        }
    }

    public static class AmministratoreSpazi extends Utente{
        public String ufficioSegreteria;
        public AmministratoreSpazi(String idUtente, String emailIstituzionale, String nome, String cognome, String ufficioSegreteria, String password) {
            super(idUtente, emailIstituzionale, nome, cognome, password);
            this.ufficioSegreteria = ufficioSegreteria;
        }

        public void configuraDisponibilitaAula(String idAula, String orari){
            spazi.stream()
            .filter(s -> s.idSpazio.equals(idAula) && s instanceof AulaDidattica)
            .map(s -> (AulaDidattica) s)
            .forEach(a -> a.dotazioniMultimediali += " | Orari: " + orari);
        }

        public String generaReportOccupazione() {
            long attive = prenotazioni.stream()
                .filter(p -> p.stato != StatoPrenotazione.ANNULLATA_NOSHOW)
                .count();
            long noShow = prenotazioni.stream()
                .filter(p -> p.stato == StatoPrenotazione.ANNULLATA_NOSHOW)
                .count();
            return String.format(
                "Report Segreteria (%s) - Spazi censiti: %d | Prenotazioni attive: %d | Annullate No-Show: %d",
                ufficioSegreteria, spazi.size(), attive, noShow
            );
        }
    }

    // --- GERARCHIA SPAZI STUDIO ---
    public static abstract class SpazioStudio {
        public String idSpazio;
        public String nome;
        public String edificio;
        public int capienzaMax;
        public int piano;

        public SpazioStudio(String idSpazio, String nome, String edificio, int capienzaMax, int piano) {
            this.idSpazio = idSpazio;
            this.nome = nome;
            this.edificio = edificio;
            this.capienzaMax = capienzaMax;
            this.piano = piano;
        }

        public boolean isDisponibile(LocalDate data, LocalTime inizio, LocalTime fine) {
            return prenotazioni.stream().noneMatch(p ->
                p.spazio.idSpazio.equals(this.idSpazio) &&
                p.data.equals(data) &&
                p.stato != StatoPrenotazione.ANNULLATA_NOSHOW &&
                !(fine.compareTo(p.oraInizio) <= 0 || inizio.compareTo(p.oraFine) >= 0)
            );
        }
    }

    public static class SalaBiblioteca extends SpazioStudio {
        public int numPostazioniTotali;

        public SalaBiblioteca(String idSpazio, String nome, String edificio, int capienzaMax, int numPostazioniTotali, int piano) {
            super(idSpazio, nome, edificio, capienzaMax, piano);
            this.numPostazioniTotali = numPostazioniTotali;
        }
    }

    public static class AulaDidattica extends SpazioStudio {
        public String dotazioniMultimediali;
        public double sogliaMinimaPercentuale = 0.15;

        public AulaDidattica(String idSpazio, String nome, String edificio, int capienzaMax, String dotazioniMultimediali, int piano) {
            super(idSpazio, nome, edificio, capienzaMax, piano);
            this.dotazioniMultimediali = dotazioniMultimediali;
        }
    }

    // --- PRENOTAZIONE E GRUPPO STUDIO ---
    public static class Prenotazione {
        public String idPrenotazione;
        public LocalDate data;
        public LocalTime oraInizio;
        public LocalTime oraFine;
        public int numPartecipanti;
        public StatoPrenotazione stato;
        public LocalDateTime timestampCheckIn;
        public Studente studente;     // Relazione "Effettua"
        public SpazioStudio spazio;   // Relazione "Riserva"

        public Prenotazione(String idPrenotazione, LocalDate data, LocalTime oraInizio, LocalTime oraFine,
                            int numPartecipanti, Studente studente, SpazioStudio spazio) {
            this.idPrenotazione = idPrenotazione;
            this.data = data;
            this.oraInizio = oraInizio;
            this.oraFine = oraFine;
            this.numPartecipanti = numPartecipanti;
            this.studente = studente;
            this.spazio = spazio;
            this.stato = StatoPrenotazione.CONFERMATA;
        }

        public boolean verificaVincoloCapienza() {
            if (spazio instanceof AulaDidattica) {
                AulaDidattica aula = (AulaDidattica) spazio;
                int minimoRichiesto = (int) Math.ceil(aula.capienzaMax * aula.sogliaMinimaPercentuale);
                return numPartecipanti >= minimoRichiesto && numPartecipanti <= aula.capienzaMax;
            }
            return numPartecipanti >= 1 && numPartecipanti <= spazio.capienzaMax;
        }

        public boolean registraCheckIn() {
            if (this.stato == StatoPrenotazione.CONFERMATA) {
                this.stato = StatoPrenotazione.ATTIVA_CHECKIN;
                this.timestampCheckIn = LocalDateTime.now();
                return true;
            }
            return false;
        }

        public void annullaPerNoShow() {
            this.stato = StatoPrenotazione.ANNULLATA_NOSHOW;
        }
    }

    public static class GruppoStudio {
        public String idGruppo;
        public String titolo;
        public String descrizione;
        public ModalitaGruppo modalita;
        public String linkRiunione;
        public int maxPartecipanti;
        public List<Studente> membri = new ArrayList<>();

        public GruppoStudio(String idGruppo, String titolo, String descrizione, ModalitaGruppo modalita, String linkRiunione, int maxPartecipanti) {
            this.idGruppo = idGruppo;
            this.titolo = titolo;
            this.descrizione = descrizione;
            this.modalita = modalita;
            this.linkRiunione = linkRiunione;
            this.maxPartecipanti = maxPartecipanti;
        }

        public boolean aggiungiMembro(Studente s) {
            if (membri.size() < maxPartecipanti && !membri.contains(s)) {
                membri.add(s);
                return true;
            }
            return false;
        }

        public String generaLinkVirtuale() {
            if (this.linkRiunione == null || this.linkRiunione.isEmpty()) {
                this.linkRiunione = "https://teams.microsoft.com/l/meetup-join/poliba-" + idGruppo;
            }
            return this.linkRiunione;
        }
    }

    // --- TUTORING E MATERIALI DIDATTICI ---
    public static class Insegnamento {
        public String codiceInsegnamento;
        public String nome;
        public int cfu;
        public int annoCorso;

        public Insegnamento(String codiceInsegnamento, String nome, int cfu, int annoCorso) {
            this.codiceInsegnamento = codiceInsegnamento;
            this.nome = nome;
            this.cfu = cfu;
            this.annoCorso = annoCorso;
        }
    }

    public static class CompetenzaTutor {
        public Insegnamento insegnamento;
        public int votoConseguito;
        public boolean verificato;

        public CompetenzaTutor(Insegnamento insegnamento, int votoConseguito, boolean verificato) {
            this.insegnamento = insegnamento;
            this.votoConseguito = votoConseguito;
            this.verificato = verificato;
        }
    }

    public static class ProfiloTutor {
        public String descrizioneTutor;
        public boolean attivo;
        public String linkRiunione; 
        public List<CompetenzaTutor> competenze = new ArrayList<>();

        public ProfiloTutor(String descrizioneTutor, boolean attivo) {
            this.descrizioneTutor = descrizioneTutor;
            this.attivo = attivo;
        }

        public void aggiornaDisponibilita(boolean disponibile) {
            this.attivo = disponibile;
        }
    }

    public static class MaterialeDidattico {
        public String idMateriale;
        public String titolo;
        public String descrizione;
        public String formatoFile;
        public String urlStorage;
        public LocalDateTime dataUpload;
        public int numDownload;
        public Studente autore;            
        public Insegnamento insegnamento;  

        public MaterialeDidattico(String idMateriale, String titolo, String descrizione, String formatoFile,
                                  String urlStorage, Studente autore, Insegnamento insegnamento) {
            this.idMateriale = idMateriale;
            this.titolo = titolo;
            this.descrizione = descrizione;
            this.formatoFile = formatoFile;
            this.urlStorage = urlStorage;
            this.dataUpload = LocalDateTime.now();
            this.numDownload = 0;
            this.autore = autore;
            this.insegnamento = insegnamento;
        }

        public void incrementaDownload() {
            this.numDownload++;
        }
    }

    // --- LISTE IN MEMORIA CONDIVISE TRA I 3 MEMBRI DEL TEAM ---
    public static final List<Studente> studenti = new ArrayList<>();
    public static final List<SpazioStudio> spazi = new ArrayList<>();
    public static final List<Prenotazione> prenotazioni = new ArrayList<>();
    public static final List<Insegnamento> insegnamenti = new ArrayList<>();
    public static final List<MaterialeDidattico> materiali = new ArrayList<>();
    public static final List<AmministratoreSpazi> amministratori = new ArrayList<>();

    static {
        // Insegnamenti di esempio
        Insegnamento ingSw = new Insegnamento("ING-INF/05", "Ingegneria del Software", 12, 3);
        Insegnamento ctrlDig = new Insegnamento("ING-INF/04", "Controllo Digitale", 9, 3);
        insegnamenti.addAll(List.of(ingSw, ctrlDig));

        // Studenti di esempio
        Studente s1 = new Studente("U01", "l.garrappa@studenti.poliba.it", "Luca", "Garrappa", "595627", "Ingegneria Informatica e dell'Automazione", "password123");
        Studente s2 = new Studente("U02", "m.rossi@studenti.poliba.it", "Mario", "Rossi", "765432", "Ingegneria Informatica e dell'Automazione", "mario123");
        Studente s3 = new Studente("U03", "g.bianchi@studenti.poliba.it", "Giulia", "Bianchi", "771234", "Ingegneria Informatica e dell'Automazione", "giulia123");
        s2.attivaProfiloTutor("Supporto su ingegneria del software");
        s2.profiloTutor.linkRiunione = "https://teams.microsoft.com/l/meetup-join/tutor-mario";
        s2.profiloTutor.competenze.add(new CompetenzaTutor(ingSw, 28, true));
        studenti.addAll(List.of(s1, s2, s3));

        // Spazi di esempio 
        spazi.add(new AulaDidattica("A1", "Aula Magna A1", "Edificio Centrale", 120, "Proiettore, Lavagna Interattiva", 1));
        spazi.add(new AulaDidattica("B1", "Aula Didattica B", "Grandi aule", 100, "Proiettore HD, Prese banco", 2));
        spazi.add(new SalaBiblioteca("BIB0", "Sala Lettura Centrale", "PolyLibrary", 30, 30, 3));

        // Materiale didattico di esempio
        materiali.add(new MaterialeDidattico(
            "MAT01", "Dispense Complete UML", "Riassunto Use Case, Sequence e Class Diagram",
            "PDF", "dispense_uml.pdf", s2, ingSw
        ));

        // Amministratore di esempio
        AmministratoreSpazi admin1 = new AmministratoreSpazi("ADM01", "segreteria@poliba.it", "Segreteria", "Didattica", "Ufficio Spazi e Aule", "admin123");
        amministratori.add(admin1);
    }

    
    public static String estraiCampoJson(String json, String chiave) {
        String pattern = "\"" + chiave + "\":";
        int idx = json.indexOf(pattern);
        if (idx == -1) return "";
        int start = idx + pattern.length();
        while (start < json.length() && (json.charAt(start) == ' ' || json.charAt(start) == '"')) start++;
        int end = start;
        boolean isString = json.charAt(start - 1) == '"';
        while (end < json.length() && (isString ? json.charAt(end) != '"' : (json.charAt(end) != ',' && json.charAt(end) != '}'))) end++;
        return json.substring(start, end).trim();
    }

    public static String hashPassword(String password) {
            try {
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                byte[] hash = md.digest(password.getBytes(StandardCharsets.UTF_8));
                StringBuilder sb = new StringBuilder();
                for (byte b : hash) {
                    sb.append(String.format("%02x", b));
                }
                return sb.toString();
            } catch (Exception e) {
                throw new RuntimeException("Errore durante l'hashing della password", e);
            }
        }
    
}
