// Recupera l'utente salvato da auth.js al login
function getUtenteCorrente() {
  const salvato = sessionStorage.getItem('utente');
  return salvato ? JSON.parse(salvato) : null;
}
let canaleChatAttivo = null;

// --- SEZIONE TUTORING ---
// Crea ricerca tutor, sezione creazione/lista gruppi di studio e vista chat
function renderTutoring() {
  const container = document.getElementById('tab-tutoring');
  if (!container) return;

  container.innerHTML = `
    <div id="vista-tutor">
      <div class="card">
        <h3>Cerca un Tutor</h3>
        <input type="text" id="filtro-corso" placeholder="Es. Ingegneria del Software o ING-INF/05">
        <input type="text" id="filtro-cdl" placeholder="Corso di Laurea (es. Ingegneria Informatica e dell'Automazione)">
        <input type="number" id="filtro-voto" placeholder="Voto minimo (es. 27)" min="18" max="30">
        <button onclick="caricaTutor()">Cerca Tutor</button>
      </div>

      <div class="card" style="display:flex; justify-content:space-between; align-items:center; flex-wrap:wrap; gap:12px;">
        <div>
          <h3 style="margin:0;">Gruppi di Studio</h3>
          <p style="margin:4px 0 0 0;">Crea un gruppo (se sei un Tutor) oppure esplora i gruppi di studio attivi.</p>
        </div>
        <button type="button" onclick="mostraVistaTutoring('gruppi')">Vai ai gruppi</button>
      </div>

      <div id="lista-tutor"></div>
    </div>

    <div id="vista-gruppi" style="display:none;">
      <div style="margin-bottom:12px;">
        <button type="button" onclick="mostraVistaTutoring('tutor')">← Torna alla Ricerca Tutor</button>
      </div>

      <div class="card">
        <h3 style="display:flex; align-items:center; gap:8px; flex-wrap:wrap;">
          Crea un Gruppo di Studio
          <span style="background:#e8edff; color:#3b4cca; font-size:0.75rem; font-weight:600; padding:4px 10px; border-radius:999px;">
            Creazione riservata ai Tutor
          </span>
        </h3>
        <form id="form-gruppo">
          <input type="text" id="grp-titolo" placeholder="Titolo del gruppo" required>
          <input type="text" id="grp-insegnamento" placeholder="Insegnamento (es. Ingegneria del Software)" required>
          <input type="date" id="grp-data" required>
          <input type="time" id="grp-ora" required>
          <select id="grp-modalita">
            <option value="PRESENZA">In Presenza</option>
            <option value="ONLINE">Online</option>
            <option value="IBRIDA">Ibrida</option>
          </select>
          <input type="url" id="grp-link" placeholder="Link riunione (opzionale, visibile solo agli iscritti)">
          <input type="number" id="grp-max" placeholder="Max partecipanti (es. 10)" min="2" max="50" value="10">
          <input type="text" id="grp-descrizione" placeholder="Breve descrizione (opzionale)">
          <button type="submit">Crea Gruppo</button>
        </form>
        <p id="grp-messaggio"></p>
      </div>

      <div id="lista-gruppi"></div>
    </div>

    <div id="vista-chat" style="display:none;">
      <div style="margin-bottom:12px;">
        <button type="button" onclick="mostraVistaTutoring('tutor')">← Torna alla Ricerca Tutor</button>
      </div>
      <div id="slot-chat-tutoring"></div>
    </div>
  `;

  document.getElementById('form-gruppo').addEventListener('submit', creaGruppo);
  caricaGruppi();
}

function mostraVistaTutoring(vista) {
  const vistaTutor = document.getElementById('vista-tutor');
  const vistaGruppi = document.getElementById('vista-gruppi');
  const vistaChat = document.getElementById('vista-chat');
  if (!vistaTutor || !vistaGruppi || !vistaChat) return;

  vistaTutor.style.display = 'none';
  vistaGruppi.style.display = 'none';
  vistaChat.style.display = 'none';

  if (vista === 'gruppi') {
    vistaGruppi.style.display = 'block';
    caricaGruppi();
  } else if (vista === 'chat') {
    vistaChat.style.display = 'block';
  } else {
    vistaTutor.style.display = 'block';
  }
}

// Recupera i tutor filtrati dal backend e genera le schede
async function caricaTutor() {
  const corso = document.getElementById('filtro-corso')?.value.trim() || '';
  const cdl = document.getElementById('filtro-cdl')?.value.trim() || '';
  const votoMin = document.getElementById('filtro-voto')?.value.trim() || '';

  const params = new URLSearchParams();
  if (corso) params.append('corso', corso);
  if (cdl) params.append('corsoDiLaurea', cdl);
  if (votoMin) params.append('votoMin', votoMin);

  const url = params.toString() ? `/api/tutor?${params.toString()}` : '/api/tutor';
  const res = await fetch(url);
  const tutor = await res.json();

  const lista = document.getElementById('lista-tutor');
  if (!tutor.length) {
    lista.innerHTML = '<div class="card"><h4>Nessun risultato</h4><p>Nessun Tutor trovato con i filtri selezionati.</p></div>';
    return;
  }

  lista.innerHTML = `<h3 style="margin:16px 0 8px;">Risultati della ricerca (${tutor.length})</h3>` + tutor.map(t => `
    <div class="card">
      <h4>${t.nome} ${t.cognome}</h4>
      <p><strong>Corso di Laurea:</strong> ${t.corsoDiLaurea}</p>
      <p><strong>Insegnamento:</strong> ${t.insegnamento} (Voto: ${t.voto}/30)</p>
      <p>${t.descrizione}</p>
      <p><strong>Contatto:</strong> ${t.email}</p>
      <button type="button" onclick="avviaChatConTutor('${t.email}')">Contatta</button>
    </div>
  `).join('');
}

// --- SEZIONE GRUPPI DI STUDIO ---
// Carica i gruppi dal backend (mostra il link e la chat solo se l'utente è iscritto)
async function caricaGruppi() {
  const utente = getUtenteCorrente();
  const email = utente ? utente.emailIstituzionale : '';
  const url = email
    ? `/api/tutor/gruppi?email=${encodeURIComponent(email)}`
    : '/api/tutor/gruppi';

  const res = await fetch(url);
  const gruppi = await res.json();

  const lista = document.getElementById('lista-gruppi');
  if (!lista) return;
  if (!gruppi.length) {
    lista.innerHTML = '<div class="card"><p>Nessun gruppo di studio attivo.</p></div>';
    return;
  }

  lista.innerHTML = gruppi.map(g => `
    <div class="card">
      <h4>${g.titolo} <small>(${g.modalita})</small></h4>
      <p>${g.descrizione}</p>
      <p><strong>Partecipanti:</strong> ${g.numMembri} / ${g.maxPartecipanti}</p>
      ${g.iscritto && g.idCanale
      ? `<button type="button" onclick="apriChatGruppo('${g.idCanale}', '${g.titolo.replace(/'/g, "\\'")}')">Apri Chat Gruppo</button>`
      : ''}
      ${!g.iscritto && g.numMembri < g.maxPartecipanti
      ? `<button type="button" onclick="iscrivitiGruppo('${g.id}')">Iscriviti al Gruppo</button>`
      : g.iscritto ? '<p style="color:green;"><strong>Sei iscritto a questo gruppo</strong></p>' : '<p>Gruppo al completo</p>'}
    </div>
  `).join('');
}

// Invia i dati del nuovo gruppo al backend
async function creaGruppo(e) {
  e.preventDefault();
  const msg = document.getElementById('grp-messaggio');
  const utente = getUtenteCorrente();

  if (!utente) {
    msg.className = 'error';
    msg.textContent = 'Devi effettuare il login per creare un gruppo.';
    return;
  }

  const payload = {
    titolo: document.getElementById('grp-titolo').value.trim(),
    insegnamento: document.getElementById('grp-insegnamento').value.trim(),
    data: document.getElementById('grp-data').value,
    ora: document.getElementById('grp-ora').value,
    modalita: document.getElementById('grp-modalita').value,
    linkRiunione: document.getElementById('grp-link').value.trim(),
    maxPartecipanti: document.getElementById('grp-max').value,
    descrizione: document.getElementById('grp-descrizione').value.trim(),
    creatoreEmail: utente.emailIstituzionale
  };

  const res = await fetch('/api/tutor/gruppi', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload)
  });

  const data = await res.json();
  if (!res.ok) {
    msg.className = 'error';
    msg.textContent = data.errore || 'Errore nella creazione del gruppo.';
    return;
  }

  msg.className = '';
  msg.style.color = 'green';
  msg.textContent = 'Gruppo creato con successo!';
  document.getElementById('form-gruppo').reset();
  caricaGruppi();
}

// Iscrive l'utente corrente a un gruppo
async function iscrivitiGruppo(idGruppo) {
  const utente = getUtenteCorrente();
  if (!utente) {
    alert('Devi effettuare il login per iscriverti a un gruppo.');
    return;
  }

  const res = await fetch('/api/tutor/gruppi/iscriviti', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      idGruppo,
      email: utente.emailIstituzionale
    })
  });

  const data = await res.json();
  if (!res.ok) {
    alert(data.errore || 'Impossibile completare l\'iscrizione.');
    return;
  }

  caricaGruppi();
}

// --- SEZIONE MATERIALI E APPUNTI ---
// Crea il form di caricamento e la barra di ricerca appunti
function renderMateriali() {
  const container = document.getElementById('tab-materiali');
  if (!container) return;

  container.innerHTML = `
    <div id="vista-lista-materiali">
      <div class="card">
        <h3>Cerca Appunti / Materiale Didattico</h3>
        <input type="text" id="filtro-mat-testo" placeholder="Cerca per titolo o parola chiave (es. UML)">
        <input type="text" id="filtro-mat-ins" placeholder="Insegnamento (es. Ingegneria del Software o ING-INF/05)">
        <select id="filtro-mat-formato">
          <option value="">Tutti i formati</option>
          <option value="PDF">PDF</option>
          <option value="PNG">PNG</option>
          <option value="JPG">JPG</option>
        </select>
        <button type="button" onclick="caricaMateriali()">Cerca Appunti</button>
      </div>

      <div class="card" style="display:flex; justify-content:space-between; align-items:center; flex-wrap:wrap; gap:12px;">
        <div>
          <h3 style="margin:0;">Condividi i tuoi appunti</h3>
          <p style="margin:4px 0 0 0;">Pubblica riassunti, dispense o schemi in formato PDF, PNG o JPG.</p>
        </div>
        <button type="button" onclick="mostraVistaMateriali('carica')">Carica Appunti</button>
      </div>

      <div id="lista-materiali"></div>
    </div>

    <div id="vista-carica-materiali" style="display:none;">
      <div style="margin-bottom:12px;">
        <button type="button" onclick="mostraVistaMateriali('lista')">← Torna agli Appunti</button>
      </div>

      <div class="card">
        <h3>Carica Appunti / Materiale Didattico</h3>
        <form id="form-materiale">
          <input type="text" id="mat-titolo" placeholder="Titolo (es. Riassunto Lezioni)" required>
          <input type="text" id="mat-descrizione" placeholder="Breve descrizione">
          <input type="text" id="mat-insegnamento" placeholder="Insegnamento (es. Ingegneria del Software)" required>
          <input type="file" id="mat-file" accept=".pdf,.png,.jpg,.jpeg" required>
          <label style="display:flex; align-items:center; gap:8px; margin:8px 0;">
            <input type="checkbox" id="mat-licenza" style="width:auto;" required>
            Accetto la licenza aperta Creative Commons (CC BY-NC-SA 4.0)
          </label>
          <button type="submit">Pubblica Materiale</button>
        </form>
        <p id="mat-messaggio"></p>
      </div>
    </div>
  `;

  document.getElementById('form-materiale').addEventListener('submit', inviaMateriale);
}

function mostraVistaMateriali(vista) {
  const vistaLista = document.getElementById('vista-lista-materiali');
  const vistaCarica = document.getElementById('vista-carica-materiali');
  if (!vistaLista || !vistaCarica) return;

  if (vista === 'carica') {
    vistaLista.style.display = 'none';
    vistaCarica.style.display = 'block';
  } else {
    vistaCarica.style.display = 'none';
    vistaLista.style.display = 'block';
  }
}

// Carica dinamicamente gli insegnamenti nel menu a tendina
async function caricaInsegnamentiSelect() {
  const datalist = document.getElementById('lista-insegnamenti');
  if (!datalist) return;

  const res = await fetch('/api/materiali/insegnamenti');
  if (!res.ok) return;

  const insegnamenti = await res.json();
  datalist.innerHTML = insegnamenti
    .map(i => `<option value="${i.nome}">${i.codice}</option>`)
    .join('');
}

// Recupera gli appunti filtrati dal backend e toglie il prefisso MAT-XXXXXX_ dal nome file
async function caricaMateriali() {
  const testo = document.getElementById('filtro-mat-testo')?.value.trim() || '';
  const ins = document.getElementById('filtro-mat-ins')?.value.trim() || '';
  const formato = document.getElementById('filtro-mat-formato')?.value || '';

  const params = new URLSearchParams();
  if (testo) params.append('q', testo);
  if (ins) params.append('insegnamento', ins);
  if (formato) params.append('formato', formato);

  const url = params.toString() ? `/api/materiali?${params.toString()}` : '/api/materiali';
  const res = await fetch(url);
  const materiali = await res.json();

  const lista = document.getElementById('lista-materiali');
  if (!materiali.length) {
    lista.innerHTML = '<div class="card"><h4>Nessun risultato</h4><p>Nessun materiale trovato con i filtri selezionati.</p></div>';
    return;
  }

  lista.innerHTML = `<h3 style="margin:16px 0 8px;">Risultati della ricerca (${materiali.length})</h3>` + materiali.map(m => `
    <div class="card">
      <h4>${m.titolo} <small>(${m.formato})</small></h4>
      <p><strong>Insegnamento:</strong> ${m.insegnamento} | <strong>Autore:</strong> ${m.autore}</p>
      <p>${m.descrizione || ''}</p>
      <p><strong>File:</strong> ${m.urlStorage.replace(/^MAT-[A-Z0-9]+_/, '')} | <strong>Download:</strong> ${m.numDownload}</p>
      <button type="button" onclick="scaricaMateriale('${m.id}', '${m.urlStorage}')">Scarica</button>
    </div>
  `).join('');
}

// Valida licenza ed estensione file, converte il file in Base64 e lo invia al server
async function inviaMateriale(e) {
  e.preventDefault();
  const msg = document.getElementById('mat-messaggio');
  const licenza = document.getElementById('mat-licenza').checked;
  const utente = getUtenteCorrente();
  if (!utente) {
    msg.className = 'error';
    msg.textContent = 'Devi effettuare il login per pubblicare del materiale.';
    return;
  }

  // Controllo lato client della licenza Creative Commons (RNF-E3)
  if (!licenza) {
    msg.className = 'error';
    msg.textContent = 'Devi accettare la licenza Creative Commons.';
    return;
  }

  // Controllo presenza del file
  const fileInput = document.getElementById('mat-file');
  const file = fileInput.files[0];
  if (!file) {
    msg.className = 'error';
    msg.textContent = 'Seleziona un file PDF, PNG o JPG.';
    return;
  }

  // Ricava l'estensione reale dal nome del file
  const partiNome = file.name.split('.');
  let formatoFile = partiNome.length > 1 ? partiNome.pop().toUpperCase() : '';

  // Converte JPEG in JPG per combaciare con il backend
  if (formatoFile === 'JPEG') {
    formatoFile = 'JPG';
  }

  // Controlla che il formato sia tra quelli ammessi (RS-8.1)
  if (!['PDF', 'PNG', 'JPG'].includes(formatoFile)) {
    msg.className = 'error';
    msg.textContent = 'Formato non ammesso. Seleziona solo file PDF, PNG o JPG.';
    return;
  }

  // Legge il file dal PC e lo converte in Base64 (togliendo l'intestazione iniziale)
  const base64 = await new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result.split(',')[1]);
    reader.onerror = reject;
    reader.readAsDataURL(file);
  });

  // Prepara il JSON usando formatoFile
  const payload = {
    titolo: document.getElementById('mat-titolo').value.trim(),
    descrizione: document.getElementById('mat-descrizione').value.trim(),
    idCorso: document.getElementById('mat-insegnamento').value,
    formato: formatoFile,
    urlStorage: file.name,
    fileBase64: base64,
    autoreEmail: utente.emailIstituzionale,
    licenzaAccettata: licenza
  };

  // Invia i dati al backend
  const res = await fetch('/api/materiali', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload)
  });

  const data = await res.json();
  if (!res.ok) {
    msg.className = 'error';
    msg.textContent = data.errore || 'Errore durante il caricamento.';
    return;
  }

  msg.className = '';
  msg.style.color = 'green';
  msg.textContent = 'Materiale pubblicato con successo!';
  document.getElementById('form-materiale').reset();
  caricaMateriali();
}

// Avvia automaticamente le due sezioni al caricamento della pagina
document.addEventListener('DOMContentLoaded', () => {
  renderTutoring();
  renderMateriali();
  renderChat();
});

// Incrementa il contatore download (POST) e apre il link esterno o il file reale da uploads/ (GET)
async function scaricaMateriale(id, urlStorage) {
  const res = await fetch('/api/materiali/download', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ id })
  });

  if (res.ok) {
    if (urlStorage && urlStorage.startsWith('http')) {
      window.open(urlStorage, '_blank');
    } else {
      window.open(`/api/materiali/file?id=${encodeURIComponent(id)}`, '_blank');
    }
    caricaMateriali();
  }
}

// --- FUNZIONI CHAT ---
function renderChat() {
  const container = document.getElementById('tab-chat');
  if (!container) return;

  container.innerHTML = `
    <div class="card" id="box-lista-canali">
      <h3>Le mie Chat</h3>
      <div id="lista-canali"></div>
    </div>

    <div id="slot-chat-tab">
      <div class="card" id="box-conversazione" style="display:none;">
        <div id="wrap-torna-chat" style="margin-bottom:12px;">
          <button type="button" onclick="tornaAListaChat()">← Torna alle Chat</button>
        </div>
        <h4 id="titolo-chat-attiva">Conversazione</h4>
        <div id="lista-messaggi" style="max-height:280px; overflow-y:auto; padding:8px; background:#f8f9fa; border-radius:8px; margin-bottom:12px;"></div>
        <form id="form-messaggio" style="display:flex; gap:8px;">
          <input type="text" id="chat-testo" placeholder="Scrivi un messaggio..." required style="flex:1; margin:0;">
          <button type="submit">Invia</button>
        </form>
      </div>
    </div>
  `;

  document.getElementById('form-messaggio').addEventListener('submit', inviaMessaggioChat);
}

function tornaAListaChat() {
  const boxLista = document.getElementById('box-lista-canali');
  const boxConv = document.getElementById('box-conversazione');
  if (boxLista) boxLista.style.display = 'block';
  if (boxConv) boxConv.style.display = 'none';
}

async function caricaCanaliChat() {
  tornaAListaChat();
  const utente = getUtenteCorrente();
  const box = document.getElementById('lista-canali');
  if (!box) return;
  if (!utente) {
    box.innerHTML = '<p class="error">Effettua il login per vedere le tue chat.</p>';
    return;
  }

  const res = await fetch(`/api/tutor/chat/canali?email=${encodeURIComponent(utente.emailIstituzionale)}`);
  const canali = await res.json();

  if (!canali.length) {
    box.innerHTML = '<p>Nessuna chat attiva. Contatta un Tutor o iscriviti a un Gruppo di Studio.</p>';
    return;
  }

  box.innerHTML = canali.map(c => `
    <div style="display:flex; justify-content:space-between; align-items:center; padding:8px 0; border-bottom:1px solid #eee;">
      <div>
        <strong>${c.nomeCanale}</strong> ${c.tipo === 'GRUPPO_STUDIO' ? '<small>(Gruppo)</small>' : ''}
      </div>
      <button type="button" onclick="apriConversazione('${c.idCanale}', '${c.nomeCanale.replace(/'/g, "\\'")}')">Apri</button>
    </div>
  `).join('');
}

async function avviaChatConTutor(emailTutor) {
  const utente = getUtenteCorrente();
  if (!utente) {
    alert('Effettua il login per contattare un Tutor.');
    return;
  }

  const res = await fetch('/api/tutor/chat/canali', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      emailMittente: utente.emailIstituzionale,
      emailDestinatario: emailTutor
    })
  });

  const data = await res.json();
  if (!res.ok) {
    alert(data.errore || 'Impossibile aprire la chat.');
    return;
  }

  mostraVistaTutoring('chat');
  apriConversazione(data.idCanale, data.nomeCanale, 'tutoring');
}

function apriChatGruppo(idCanale, titoloGruppo) {
  mostraVistaTutoring('chat');
  apriConversazione(idCanale, titoloGruppo, 'tutoring');
}

async function apriConversazione(idCanale, nomeCanale, dove = 'tab') {
  canaleChatAttivo = idCanale;
  const box = document.getElementById('box-conversazione');
  const boxLista = document.getElementById('box-lista-canali');
  const wrapTorna = document.getElementById('wrap-torna-chat');
  const destinazione = dove === 'tutoring'
    ? document.getElementById('slot-chat-tutoring')
    : document.getElementById('slot-chat-tab');

  if (dove === 'tab') {
    if (boxLista) boxLista.style.display = 'none';
    if (wrapTorna) wrapTorna.style.display = 'block';
  } else {
    if (wrapTorna) wrapTorna.style.display = 'none';
  }

  if (box && destinazione) {
    destinazione.appendChild(box);
    box.style.display = 'block';
  }

  document.getElementById('titolo-chat-attiva').textContent = nomeCanale;
  await caricaMessaggiChat();
}

async function caricaMessaggiChat() {
  if (!canaleChatAttivo) return;
  const utente = getUtenteCorrente();
  const res = await fetch(`/api/tutor/chat/messaggi?idCanale=${encodeURIComponent(canaleChatAttivo)}`);
  const messaggi = await res.json();

  const lista = document.getElementById('lista-messaggi');
  if (!messaggi.length) {
    lista.innerHTML = '<p style="color:#666;">Nessun messaggio ancora. Scrivi il primo!</p>';
    return;
  }

  lista.innerHTML = messaggi.map(m => {
    const mio = utente && m.mittenteEmail.toLowerCase() === utente.emailIstituzionale.toLowerCase();
    return `
      <div style="margin-bottom:8px; text-align:${mio ? 'right' : 'left'};">
        <div style="display:inline-block; padding:8px 12px; border-radius:10px; background:${mio ? '#d4f5ee' : '#ffffff'}; border:1px solid #ddd; max-width:80%; text-align:left;">
          <small style="color:#555;"><strong>${mio ? 'Tu' : m.mittenteNome}</strong> · ${m.timestamp}</small><br>
          <span>${m.testo}</span>
        </div>
      </div>
    `;
  }).join('');
  lista.scrollTop = lista.scrollHeight;
}

async function inviaMessaggioChat(e) {
  e.preventDefault();
  const utente = getUtenteCorrente();
  const input = document.getElementById('chat-testo');
  const testo = input.value.trim();

  if (!utente || !canaleChatAttivo || !testo) return;

  const res = await fetch('/api/tutor/chat/messaggi', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      idCanale: canaleChatAttivo,
      mittenteEmail: utente.emailIstituzionale,
      testo: testo
    })
  });

  if (res.ok) {
    input.value = '';
    await caricaMessaggiChat();
  }
}