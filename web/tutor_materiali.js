// Recupera l'utente salvato da auth.js al login
function getUtenteCorrente() {
  const salvato = sessionStorage.getItem('utente');
  return salvato ? JSON.parse(salvato) : null;
}

// --- SEZIONE TUTORING ---
function renderTutoring() {
  const container = document.getElementById('tab-tutoring');
  if (!container) return;

  container.innerHTML = `
    <div class="card">
      <h3>Cerca un Tutor</h3>
      <input type="text" id="filtro-corso" placeholder="Es. Ingegneria del Software o ING-INF/05">
      <input type="text" id="filtro-cdl" placeholder="Corso di Laurea (es. Informatica)">
      <input type="number" id="filtro-voto" placeholder="Voto minimo (es. 27)" min="18" max="30">
      <button onclick="caricaTutor()">Cerca Tutor</button>
    </div>
    <div id="lista-tutor"></div>
  `;

  caricaTutor();
}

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
    lista.innerHTML = '<div class="card"><p>Nessun tutor trovato con questi filtri.</p></div>';
    return;
  }

  lista.innerHTML = tutor.map(t => `
    <div class="card">
      <h4>${t.nome} ${t.cognome}</h4>
      <p><strong>Corso di Laurea:</strong> ${t.corsoDiLaurea}</p>
      <p><strong>Insegnamento:</strong> ${t.insegnamento} (Voto: ${t.voto}/30)</p>
      <p>${t.descrizione}</p>
      <p><strong>Contatto:</strong> ${t.email}</p>
      ${t.linkRiunione ? `<a href="${t.linkRiunione}" target="_blank"><button type="button">Apri Link Riunione</button></a>` : ''}
    </div>
  `).join('');
}

// --- SEZIONE MATERIALI E APPUNTI ---
function renderMateriali() {
  const container = document.getElementById('tab-materiali');
  if (!container) return;

  container.innerHTML = `
    <div class="card">
      <h3>Carica Appunti / Materiale Didattico</h3>
      <form id="form-materiale">
        <input type="text" id="mat-titolo" placeholder="Titolo (es. Riassunto Lezioni)" required>
        <input type="text" id="mat-descrizione" placeholder="Breve descrizione">
        <select id="mat-insegnamento">
          <option value="ING-INF/05">Ingegneria del Software (ING-INF/05)</option>
          <option value="ING-INF/04">Controllo Digitale (ING-INF/04)</option>
        </select>
        <select id="mat-formato">
          <option value="PDF">PDF</option>
          <option value="PNG">PNG</option>
          <option value="JPG">JPG</option>
        </select>
        <input type="text" id="mat-url" placeholder="Nome file o link (es. appunti_es1.pdf)" required>
        <label style="display:flex; align-items:center; gap:8px; margin:8px 0;">
          <input type="checkbox" id="mat-licenza" style="width:auto;" required>
          Accetto la licenza aperta Creative Commons (CC BY-NC-SA 4.0)
        </label>
        <button type="submit">Pubblica Materiale</button>
      </form>
      <p id="mat-messaggio"></p>
    </div>
    <div id="lista-materiali"></div>
  `;

  document.getElementById('form-materiale').addEventListener('submit', inviaMateriale);
  caricaMateriali();
}

async function caricaMateriali() {
  const res = await fetch('/api/materiali');
  const materiali = await res.json();

  const lista = document.getElementById('lista-materiali');
  if (!materiali.length) {
    lista.innerHTML = '<div class="card"><p>Nessun materiale caricato.</p></div>';
    return;
  }

  lista.innerHTML = materiali.map(m => `
    <div class="card">
      <h4>${m.titolo} <small>(${m.formato})</small></h4>
      <p><strong>Insegnamento:</strong> ${m.insegnamento} | <strong>Autore:</strong> ${m.autore}</p>
      <p>${m.descrizione || ''}</p>
      <p><strong>File:</strong> ${m.urlStorage} | <strong>Download:</strong> ${m.numDownload}</p>
      <button type="button" onclick="scaricaMateriale('${m.id}', '${m.urlStorage}')">Scarica</button>
    </div>
  `).join('');
}

async function inviaMateriale(e) {
  e.preventDefault();
  const msg = document.getElementById('mat-messaggio');
  const licenza = document.getElementById('mat-licenza').checked;

  if (!licenza) {
    msg.className = 'error';
    msg.textContent = 'Devi accettare la licenza Creative Commons.';
    return;
  }

  const utente = getUtenteCorrente();
  const payload = {
    titolo: document.getElementById('mat-titolo').value.trim(),
    descrizione: document.getElementById('mat-descrizione').value.trim(),
    codiceInsegnamento: document.getElementById('mat-insegnamento').value,
    formato: document.getElementById('mat-formato').value,
    urlStorage: document.getElementById('mat-url').value.trim(),
    autoreEmail: utente ? utente.emailIstituzionale : '',
    licenzaAccettata: licenza
  };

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
});

async function scaricaMateriale(id, urlStorage) {
  const res = await fetch('/api/materiali/download', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ id })
  });

  if (res.ok) {
    if (urlStorage && urlStorage.startsWith('http')) {
      window.open(urlStorage, '_blank');
    }
    caricaMateriali();
  }
}