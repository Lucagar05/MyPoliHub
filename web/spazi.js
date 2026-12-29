document.addEventListener("DOMContentLoaded", () => {
  const listaSpaziEl = document.getElementById("lista-spazi");
  const selectSpazioEl = document.getElementById("select-spazio");
  const miePrenotazioniEl = document.getElementById("mie-prenotazioni");
  const formPrenota = document.getElementById("form-prenota-spazio");
  const esitoEl = document.getElementById("esito-spazi");
  const dataInput = document.getElementById("data-spazio");
  const oraInizioEl = document.getElementById("ora-inizio-spazio");
  const oraFineEl = document.getElementById("ora-fine-spazio");
  const submitBtn = formPrenota ? formPrenota.querySelector("button[type='submit']") : null;
  const gruppoPartecipantiEl = document.getElementById("gruppo-partecipanti");
  const partecipantiInput = document.getElementById("partecipanti-spazio");

  function aggiornaCampoPartecipanti() {
    if (!gruppoPartecipantiEl || !selectSpazioEl) return;
    const isAulaGrande = selectSpazioEl.value === "SP03" || selectSpazioEl.value === "SP04";
    gruppoPartecipantiEl.style.display = isAulaGrande ? "block" : "none";
    if (!isAulaGrande && partecipantiInput) {
      partecipantiInput.value = "1";
    }
  }

  if (selectSpazioEl) {
    selectSpazioEl.addEventListener("change", aggiornaCampoPartecipanti);
  }

  if (!listaSpaziEl) return;

  function calcolaPasqua(year) {
    const a = year % 19;
    const b = Math.floor(year / 100);
    const c = year % 100;
    const d = Math.floor(b / 4);
    const e = b % 4;
    const f = Math.floor((b + 8) / 25);
    const g = Math.floor((b - f + 1) / 3);
    const h = (19 * a + b - d - g + 15) % 30;
    const i = Math.floor(c / 4);
    const k = c % 4;
    const l = (32 + 2 * e + 2 * i - h - k) % 7;
    const m = Math.floor((a + 11 * h + 22 * l) / 451);
    const month = Math.floor((h + l - 7 * m + 114) / 31);
    const day = ((h + l - 7 * m + 114) % 31) + 1;
    return new Date(year, month - 1, day);
  }

  function formatDateISO(d) {
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, "0");
    const day = String(d.getDate()).padStart(2, "0");
    return `${y}-${m}-${day}`;
  }

  function isMezzaGiornata(dateStr) {
    if (!dateStr) return false;
    const [y, m, d] = dateStr.split("-").map(Number);
    const dateObj = new Date(y, m - 1, d);
    return dateObj.getDay() === 6 || (m === 12 && d === 31);
  }

  function getMotivoChiusuraLocale(dateStr) {
    if (!dateStr) return null;
    const [y, m, d] = dateStr.split("-").map(Number);
    const dateObj = new Date(y, m - 1, d);

    if (dateObj.getDay() === 0) {
      return "La domenica la biblioteca, i laboratori e le aule studio sono chiuse.";
    }

    let nomeFesta = null;
    if (m === 1 && d === 1) nomeFesta = "Capodanno (1 Gennaio)";
    else if (m === 1 && d === 6) nomeFesta = "Epifania (6 Gennaio)";
    else if (m === 4 && d === 25) nomeFesta = "Festa della Liberazione (25 Aprile)";
    else if (m === 5 && d === 1) nomeFesta = "Festa dei Lavoratori (1 Maggio)";
    else if (m === 5 && d === 8) nomeFesta = "San Nicola - Festa Patronale di Bari (8 Maggio)";
    else if (m === 6 && d === 2) nomeFesta = "Festa della Repubblica (2 Giugno)";
    else if (m === 8 && d === 15) nomeFesta = "Ferragosto (15 Agosto)";
    else if (m === 11 && d === 1) nomeFesta = "Ognissanti (1 Novembre)";
    else if (m === 12 && d === 8) nomeFesta = "Immacolata Concezione (8 Dicembre)";
    else if (m === 12 && d === 24) nomeFesta = "Vigilia di Natale (24 Dicembre)";
    else if (m === 12 && d === 25) nomeFesta = "Natale (25 Dicembre)";
    else if (m === 12 && d === 26) nomeFesta = "Santo Stefano (26 Dicembre)";
    else {
      const pasqua = calcolaPasqua(y);
      const pasquetta = new Date(pasqua);
      pasquetta.setDate(pasqua.getDate() + 1);
      if (dateStr === formatDateISO(pasqua)) nomeFesta = "Pasqua";
      else if (dateStr === formatDateISO(pasquetta)) nomeFesta = "Lunedì dell'Angelo (Pasquetta)";
    }

    if (nomeFesta) {
      return `Giorno festivo (${nomeFesta}): la biblioteca, i laboratori e le aule studio sono chiuse.`;
    }
    return null;
  }

  function toMinuti(hhmm) {
    if (!hhmm || !hhmm.includes(":")) return -1;
    const [h, m] = hhmm.split(":").map(Number);
    return h * 60 + m;
  }

  // Formula identica al server Java per garantire 100% di coerenza sui posti disponibili
  function calcolaPostiLiberiSlot(spazio, epochDay, dateStr, slotMin, prenotazioniAttive) {
    let idNum = 0;
    for (let i = 0; i < spazio.id.length; i++) {
      idNum += spazio.id.charCodeAt(i) * (i + 1);
    }

    const seed = Math.abs(epochDay * 37 + idNum * 13 + Math.floor(slotMin / 30) * 7);
    let percOccupata = 15 + (seed % 51);
    const ora = Math.floor(slotMin / 60);
    if ((ora >= 10 && ora <= 12) || (ora >= 15 && ora <= 17)) {
      percOccupata = Math.min(80, percOccupata + 12);
    }

    const occupatiBase = Math.round(spazio.capienzaTotale * (percOccupata / 100.0));

    const prenSlot = (prenotazioniAttive || []).filter(p => {
      if (p.spazioId !== spazio.id || p.data !== dateStr) return false;
      const pInizio = toMinuti(p.oraInizio);
      const pFine = toMinuti(p.oraFine);
      return slotMin >= pInizio && slotMin < pFine;
    }).length;

    return Math.max(0, spazio.capienzaTotale - occupatiBase - prenSlot);
  }

  function calcolaDisponibilitaFascia(spazio, dateStr, oraInizio, oraFine, prenotazioniAttive, prenotazioniSaleTutor) {
    if (getMotivoChiusuraLocale(dateStr) !== null) {
      return 0;
    }

    let minInizio = toMinuti(oraInizio);
    let minFine = toMinuti(oraFine);
    if (minInizio < 0 || minFine <= minInizio) {
      minInizio = 540;
      minFine = 660;
    }

    if (spazio.soloTutor) {
      const tuttePrenSala = [...(prenotazioniAttive || []), ...(prenotazioniSaleTutor || [])];
      const isOccupata = tuttePrenSala.some(p => {
        if (p.spazioId !== spazio.id || p.data !== dateStr) return false;
        const pInizio = toMinuti(p.oraInizio);
        const pFine = toMinuti(p.oraFine);
        return minInizio < pFine && minFine > pInizio;
      });
      return isOccupata ? 0 : 1;
    }

    const [y, m, d] = dateStr.split("-").map(Number);
    const epochDay = Math.floor(Date.UTC(y, m - 1, d) / 86400000);

    let minLiberi = spazio.capienzaTotale;
    for (let t = minInizio; t < minFine; t += 30) {
      const liberiSlot = calcolaPostiLiberiSlot(spazio, epochDay, dateStr, t, prenotazioniAttive);
      if (liberiSlot < minLiberi) {
        minLiberi = liberiSlot;
      }
    }
    return minLiberi;
  }

  // Finestra di prenotazione: da oggi fino a massimo +2 giorni (es. il 25 si prenota fino al 27)
  const oggiDate = new Date();
  oggiDate.setHours(0, 0, 0, 0);
  const oggiStr = formatDateISO(oggiDate);

  const maxDateObj = new Date(oggiDate);
  maxDateObj.setDate(oggiDate.getDate() + 2);
  const maxStr = formatDateISO(maxDateObj);

  if (dataInput) {
    dataInput.min = oggiStr;
    dataInput.max = maxStr;

    const primaDataAperta = new Date(oggiDate);
    while (
      getMotivoChiusuraLocale(formatDateISO(primaDataAperta)) !== null &&
      primaDataAperta <= maxDateObj
    ) {
      primaDataAperta.setDate(primaDataAperta.getDate() + 1);
    }
    dataInput.value = primaDataAperta <= maxDateObj ? formatDateISO(primaDataAperta) : oggiStr;
  }

  function isDataFuoriFinestra(dateStr) {
    if (!dateStr) return false;
    return dateStr < oggiStr || dateStr > maxStr;
  }

  function formattaMinuti(minutiTotali) {
    const ore = String(Math.floor(minutiTotali / 60)).padStart(2, "0");
    const min = String(minutiTotali % 60).padStart(2, "0");
    return `${ore}:${min}`;
  }

  function getMinutiChiusura() {
    const dateStr = dataInput ? dataInput.value : "";
    if (getMotivoChiusuraLocale(dateStr) !== null) return 0;
    if (isMezzaGiornata(dateStr)) return 780;
    return 1260;
  }

  function popolaOrari() {
    if (!oraInizioEl || !oraFineEl) return;
    const dateStr = dataInput ? dataInput.value : "";
    const motivoChiusura = getMotivoChiusuraLocale(dateStr);
    const chiusura = getMinutiChiusura();

    oraInizioEl.innerHTML = "";
    oraFineEl.innerHTML = "";

    if (isDataFuoriFinestra(dateStr)) {
      const optBloccato1 = document.createElement("option");
      optBloccato1.value = "";
      optBloccato1.textContent = "Non prenotabile";
      oraInizioEl.appendChild(optBloccato1);

      const optBloccato2 = document.createElement("option");
      optBloccato2.value = "";
      optBloccato2.textContent = "Non prenotabile";
      oraFineEl.appendChild(optBloccato2);

      oraInizioEl.disabled = true;
      oraFineEl.disabled = true;
      if (submitBtn) submitBtn.disabled = true;

      esitoEl.textContent = `Puoi prenotare con al massimo 2 giorni di anticipo (dal ${oggiStr} al ${maxStr}).`;
      esitoEl.style.color = "#dc2626";
      return;
    }

    if (chiusura === 0) {
      const optChiuso1 = document.createElement("option");
      optChiuso1.value = "";
      optChiuso1.textContent = "Chiuso";
      oraInizioEl.appendChild(optChiuso1);

      const optChiuso2 = document.createElement("option");
      optChiuso2.value = "";
      optChiuso2.textContent = "Chiuso";
      oraFineEl.appendChild(optChiuso2);

      oraInizioEl.disabled = true;
      oraFineEl.disabled = true;
      if (submitBtn) submitBtn.disabled = true;

      esitoEl.textContent = motivoChiusura;
      esitoEl.style.color = "#dc2626";
      return;
    }

    oraInizioEl.disabled = false;
    oraFineEl.disabled = false;
    if (submitBtn) submitBtn.disabled = false;

    if (isMezzaGiornata(dateStr)) {
      const [, m, d] = dateStr.split("-").map(Number);
      if (m === 12 && d === 31) {
        esitoEl.textContent = "Nota: il 31 dicembre la biblioteca, i laboratori e le aule studio fanno mezza giornata e chiudono alle 13:00.";
      } else {
        esitoEl.textContent = "Nota: il sabato la biblioteca, i laboratori e le aule studio fanno mezza giornata e chiudono alle 13:00.";
      }
      esitoEl.style.color = "#d97706";
    } else {
      esitoEl.textContent = "";
    }

    const ultimoInizio = chiusura - 60;
    for (let m = 540; m <= ultimoInizio; m += 30) {
      const orario = formattaMinuti(m);
      const opt = document.createElement("option");
      opt.value = orario;
      opt.textContent = orario;
      oraInizioEl.appendChild(opt);
    }

    oraInizioEl.value = "09:00";
    aggiornaOrariFine();
  }

  function aggiornaOrariFine() {
    if (!oraInizioEl || !oraFineEl || oraInizioEl.disabled) return;
    const chiusura = getMinutiChiusura();
    const [h, m] = oraInizioEl.value.split(":").map(Number);
    const inizioMinuti = h * 60 + m;
    const precedenteFine = oraFineEl.value;

    const minFineConsentita = inizioMinuti + 60;
    const maxFineConsentita = Math.min(inizioMinuti + 240, chiusura);

    oraFineEl.innerHTML = "";
    for (let t = minFineConsentita; t <= maxFineConsentita; t += 30) {
      const orario = formattaMinuti(t);
      const opt = document.createElement("option");
      opt.value = orario;
      opt.textContent = orario;
      oraFineEl.appendChild(opt);
    }

    if ([...oraFineEl.options].some(o => o.value === precedenteFine)) {
      oraFineEl.value = precedenteFine;
    } else {
      const defaultFine = formattaMinuti(Math.min(inizioMinuti + 120, maxFineConsentita));
      oraFineEl.value = defaultFine;
    }
  }

  if (dataInput) {
    dataInput.addEventListener("change", () => {
      popolaOrari();
      caricaDatiSpazi();
    });
  }
  if (oraInizioEl) {
    oraInizioEl.addEventListener("change", () => {
      aggiornaOrariFine();
      caricaDatiSpazi();
    });
  }
  if (oraFineEl) {
    oraFineEl.addEventListener("change", () => {
      caricaDatiSpazi();
    });
  }

  if (oraInizioEl) {
    popolaOrari();
  }

    function getUtenteCorrente() {
    try {
      const raw = sessionStorage.getItem("utente");
      return raw ? JSON.parse(raw) : { matricola: "" };
    } catch {
      return { matricola: "" };
    }
  }


  function isUtenteTutor(user) {
    const testoPagina = (document.body.innerText || "").toUpperCase();
    if (testoPagina.includes("TUTOR ATTIVO") || testoPagina.includes("DISATTIVA TUTOR")) {
      return true;
    }
    if (testoPagina.includes("TUTOR NON ATTIVO") || testoPagina.includes("DIVENTA TUTOR")) {
      return false;
    }

    if (user && typeof user === "object") {
      const str = JSON.stringify(user).toLowerCase();
      if (
        str.includes('"tutor":true') ||
        str.includes('"istutor":true') ||
        str.includes('"tutorattivo":true') ||
        str.includes('"ruolo":"tutor"') ||
        str.includes('"role":"tutor"') ||
        str.includes('"tipo":"tutor"')
      ) {
        return true;
      }
    }
    return false;
  }

  async function caricaDatiSpazi() {
    const user = getUtenteCorrente();
    const utenteTutor = isUtenteTutor(user);
    const dataSelezionata = dataInput ? dataInput.value : oggiStr;
    const oraInizioSel = (oraInizioEl && !oraInizioEl.disabled) ? oraInizioEl.value : "09:00";
    const oraFineSel = (oraFineEl && !oraFineEl.disabled) ? oraFineEl.value : "11:00";
    const motivoChiusura = getMotivoChiusuraLocale(dataSelezionata);
    const fuoriFinestra = isDataFuoriFinestra(dataSelezionata);
    const isChiuso = motivoChiusura !== null || fuoriFinestra;

    try {
      const res = await fetch(
        `/api/spazi?matricola=${encodeURIComponent(user.matricola || "")}&data=${encodeURIComponent(dataSelezionata)}&oraInizio=${encodeURIComponent(oraInizioSel)}&oraFine=${encodeURIComponent(oraFineSel)}&_t=${Date.now()}`
      );
      const data = await res.json();

      const spazioPrecedente = selectSpazioEl.value;
      listaSpaziEl.innerHTML = "";
      selectSpazioEl.innerHTML = "";

      let almenoUnoDisponibile = false;

      data.spazi.forEach(spazio => {
        const soloTutor = Boolean(spazio.soloTutor) || spazio.id === "SP03" || spazio.id === "SP04";
        const bloccatoPerRuolo = soloTutor && !utenteTutor;

        const liberiEffettivi = isChiuso ? 0 : spazio.postiLiberi;

        const disponibile = !isChiuso && !bloccatoPerRuolo && liberiEffettivi > 0;
        if (disponibile) almenoUnoDisponibile = true;

        let badgeColor = "#16a34a";
        let badgeText = "";

        if (fuoriFinestra) {
          badgeColor = "#64748b";
          badgeText = "Non ancora prenotabile";
        } else if (motivoChiusura !== null) {
          badgeColor = "#dc2626";
          badgeText = "Chiuso";
        } else if (soloTutor) {
          if (liberiEffettivi > 0) {
            badgeColor = "#16a34a";
            badgeText = "Libera";
          } else {
            badgeColor = "#dc2626";
            badgeText = "Occupata";
          }
        } else {
          if (liberiEffettivi > 0) {
            badgeColor = "#16a34a";
            badgeText = `${liberiEffettivi} / ${spazio.capienzaTotale} posti liberi`;
          } else {
            badgeColor = "#dc2626";
            badgeText = "Al completo";
          }
        }

        const tagTutor = soloTutor
          ? `<span style="background: #e0e7ff; color: #3730a3; font-size: 0.75em; padding: 2px 7px; border-radius: 6px; margin-left: 6px; font-weight: 600;">Prenotazione riservata ai Tutor</span>`
          : "";

        const card = document.createElement("div");
        card.style.cssText = `border: 1px solid #cbd5e1; border-radius: 6px; padding: 12px; display: flex; justify-content: space-between; align-items: center; background: ${bloccatoPerRuolo ? "#f1f5f9" : "#f8fafc"}; opacity: ${bloccatoPerRuolo ? "0.85" : "1"};`;
        card.innerHTML = `
          <div>
            <strong>${spazio.nome}</strong>${tagTutor}<br>
            <small style="color: #475569;">${spazio.edificio}</small>
          </div>
          <span style="background: ${badgeColor}; color: white; padding: 4px 10px; border-radius: 12px; font-size: 0.85em; font-weight: bold;">
            ${badgeText}
          </span>
        `;
        listaSpaziEl.appendChild(card);

        const opt = document.createElement("option");
        opt.value = spazio.id;
        if (fuoriFinestra) {
          opt.textContent = `${spazio.nome} (Non ancora prenotabile)`;
        } else if (motivoChiusura !== null) {
          opt.textContent = `${spazio.nome} (Chiuso)`;
        } else if (soloTutor) {
          if (liberiEffettivi > 0) {
            opt.textContent = bloccatoPerRuolo
              ? `${spazio.nome} (Libera - Solo Tutor)`
              : `${spazio.nome} (Libera)`;
          } else {
            opt.textContent = `${spazio.nome} (Occupata)`;
          }
        } else {
          if (liberiEffettivi > 0) {
            opt.textContent = `${spazio.nome} (${liberiEffettivi} liberi)`;
          } else {
            opt.textContent = `${spazio.nome} (Al completo)`;
          }
        }
        opt.disabled = !disponibile;
        selectSpazioEl.appendChild(opt);
      });

      const optMantenuta = [...selectSpazioEl.options].find(o => o.value === spazioPrecedente && !o.disabled);
      if (optMantenuta) {
        selectSpazioEl.value = spazioPrecedente;
      } else {
        const primaOpzioneValida = [...selectSpazioEl.options].find(o => !o.disabled);
        if (primaOpzioneValida) {
          selectSpazioEl.value = primaOpzioneValida.value;
        }
      }
      aggiornaCampoPartecipanti();

      if (submitBtn) {
        submitBtn.disabled = isChiuso || !almenoUnoDisponibile;
      }

      if (!data.prenotazioni || data.prenotazioni.length === 0) {
        miePrenotazioniEl.innerHTML = "<p style='color:#64748b;'>Nessuna prenotazione attiva al momento.</p>";
      } else {
        miePrenotazioniEl.innerHTML = "";
        data.prenotazioni.forEach(p => {
          const row = document.createElement("div");
          row.style.cssText = "border: 1px solid #cbd5e1; border-radius: 6px; padding: 10px; margin-bottom: 8px; display: flex; justify-content: space-between; align-items: center;";
          row.innerHTML = `
            <div>
              <strong>${p.nomeSpazio}</strong><br>
              <small>Data: <b>${p.data}</b> | Orario: <b>${p.oraInizio} - ${p.oraFine}</b></small>
            </div>
            <button type="button" class="secondary btn-annulla-spazio" data-id="${p.idPrenotazione}" style="width: auto; padding: 6px 12px;">
              Annulla
            </button>
          `;
          miePrenotazioniEl.appendChild(row);
        });

        document.querySelectorAll(".btn-annulla-spazio").forEach(btn => {
          btn.addEventListener("click", () => annullaPrenotazione(btn.dataset.id));
        });
      }
    } catch (err) {
      console.error("Errore caricamento spazi:", err);
    }
  }

  formPrenota.addEventListener("submit", async (e) => {
    e.preventDefault();
    const dateVal = dataInput ? dataInput.value : "";
    if (isDataFuoriFinestra(dateVal)) {
      esitoEl.textContent = `Puoi prenotare con al massimo 2 giorni di anticipo (dal ${oggiStr} al ${maxStr}).`;
      esitoEl.style.color = "#dc2626";
      return;
    }

    const motivo = getMotivoChiusuraLocale(dateVal);
    if (motivo) {
      esitoEl.textContent = motivo;
      esitoEl.style.color = "#dc2626";
      return;
    }

    const user = getUtenteCorrente();
    const ruoloEffettivo = isUtenteTutor(user) ? "tutor" : "studente";
    const params = new URLSearchParams();
    params.append("action", "prenota");
    params.append("spazioId", selectSpazioEl.value);
    params.append("matricola", user.matricola || "000000");
    params.append("ruolo", ruoloEffettivo);
    params.append("data", dateVal);
    params.append("oraInizio", oraInizioEl.value);
    params.append("oraFine", oraFineEl.value);
    params.append("numPartecipanti", partecipantiInput ? partecipantiInput.value : "1");

    const res = await fetch("/api/spazi", {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: params.toString()
    });
    const result = await res.json();

    esitoEl.textContent = result.messaggio;
    esitoEl.style.color = result.ok ? "#16a34a" : "#dc2626";

    if (result.ok) {
      caricaDatiSpazi();
    }
  });

  async function annullaPrenotazione(idPrenotazione) {
    const params = new URLSearchParams();
    params.append("action", "cancella");
    params.append("idPrenotazione", idPrenotazione);

    const res = await fetch("/api/spazi", {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: params.toString()
    });
    const result = await res.json();

    esitoEl.textContent = result.messaggio;
    esitoEl.style.color = result.ok ? "#16a34a" : "#dc2626";
    if (result.ok) {
      caricaDatiSpazi();
    }
  }

  caricaDatiSpazi();
  document.querySelectorAll(".tab-btn, button").forEach(btn => {
    btn.addEventListener("click", () => setTimeout(caricaDatiSpazi, 200));
  });
});