function compilaDemo() {
  document.getElementById('email').value = 'l.garrappa@studenti.poliba.it';
  document.getElementById('password').value = 'password123';
}

document.getElementById('login-form').addEventListener('submit', async (e) => {
  e.preventDefault();
  const email = document.getElementById('email').value;
  const password = document.getElementById('password').value;

  const res = await fetch('/api/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email, password })
  });
  const data = await res.json();

  if (!res.ok) {
    document.getElementById('login-error').textContent = data.errore;
    return;
  }
  sessionStorage.setItem('utente', JSON.stringify(data));
  mostraApp(data);
});

function mostraRegistrazione(attiva) {
  document.getElementById('login-form').classList.toggle('hidden', attiva);
  document.getElementById('register-form').classList.toggle('hidden', !attiva);
  document.getElementById('login-error').textContent = '';
  const regErr = document.getElementById('register-error');
  if (regErr) regErr.textContent = '';
}

document.getElementById('register-form')?.addEventListener('submit', async (e) => {
  e.preventDefault();
  const payload = {
    nome: document.getElementById('reg-nome').value,
    cognome: document.getElementById('reg-cognome').value,
    matricola: document.getElementById('reg-matricola').value,
    corsoDiLaurea: document.getElementById('reg-corso').value,
    email: document.getElementById('reg-email').value,
    password: document.getElementById('reg-password').value
  };

  const res = await fetch('/api/register', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload)
  });
  const data = await res.json();

  if (!res.ok) {
    document.getElementById('register-error').textContent = data.errore;
    return;
  }

  sessionStorage.setItem('utente', JSON.stringify(data));
  mostraApp(data);
});

function mostraApp(utente) {
  document.getElementById('login-view').classList.add('hidden');
  document.getElementById('app-view').classList.remove('hidden');
  document.getElementById('user-info').textContent = `${utente.nome} ${utente.cognome} (Matr. ${utente.matricola}) `;
  aggiornaVistaProfilo(utente);
}

function logout() {
  sessionStorage.removeItem('utente');
  location.reload();
}

function apriTab(idTab, btn) {
  document.querySelectorAll('.tab-content').forEach(el => el.classList.add('hidden'));
  document.querySelectorAll('.tab-btn').forEach(b => b.classList.remove('active'));
  document.getElementById(idTab).classList.remove('hidden');
  btn.classList.add('active');
}

const salvato = sessionStorage.getItem('utente');
if (salvato) mostraApp(JSON.parse(salvato));

function aggiornaVistaProfilo(utente) {
  const nomeEl = document.getElementById('prof-nome');
  if (!nomeEl) return;
  nomeEl.value = utente.nome || '';
  document.getElementById('prof-cognome').value = utente.cognome || '';
  document.getElementById('prof-corso').value = utente.corsoDiLaurea || '';

  const descEl = document.getElementById('tutor-descrizione');
  if (descEl) descEl.value = utente.descrizioneTutor || '';
  const compEl = document.getElementById('tutor-competenze');
  if (compEl) compEl.value = utente.competenze || '';

  const label = document.getElementById('tutor-stato-label');
  const btn = document.getElementById('btn-toggle-tutor');
  if (utente.tutorAttivo) {
    label.textContent = 'Stato attuale: Tutor ATTIVO';
    btn.textContent = 'Disattiva Tutor';
    btn.classList.add('secondary');
  } else {
    label.textContent = 'Stato attuale: Tutor NON attivo';
    btn.textContent = 'Attiva come Tutor';
    btn.classList.remove('secondary');
  }
}

document.getElementById('profilo-form')?.addEventListener('submit', async (e) => {
  e.preventDefault();
  const utente = JSON.parse(sessionStorage.getItem('utente'));
  const res = await fetch('/api/profilo', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      idUtente: utente.idUtente,
      nome: document.getElementById('prof-nome').value,
      cognome: document.getElementById('prof-cognome').value,
      corsoDiLaurea: document.getElementById('prof-corso').value
    })
  });
  const data = await res.json();
  const msg = document.getElementById('profilo-msg');
  if (!res.ok) {
    msg.textContent = data.errore;
    msg.className = 'error';
    return;
  }
  sessionStorage.setItem('utente', JSON.stringify(data));
  mostraApp(data);
  msg.textContent = 'Profilo aggiornato con successo!';
  msg.className = '';
});

async function toggleTutor() {
  const utente = JSON.parse(sessionStorage.getItem('utente'));
  const nuovoStato = !utente.tutorAttivo;
  const descrizione = document.getElementById('tutor-descrizione').value;
  const competenze = document.getElementById('tutor-competenze')?.value || '';

  const res = await fetch('/api/profilo/tutor', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      idUtente: utente.idUtente,
      attivo: nuovoStato,
      descrizione,
      competenze
    })
  });
  const data = await res.json();
  if (!res.ok) return;

  sessionStorage.setItem('utente', JSON.stringify(data));
  mostraApp(data);
  if (typeof caricaTutor === 'function') caricaTutor();
}

