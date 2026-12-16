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

function mostraApp(utente) {
  document.getElementById('login-view').classList.add('hidden');
  document.getElementById('app-view').classList.remove('hidden');
  document.getElementById('user-info').textContent = `${utente.nome} ${utente.cognome} (Matr. ${utente.matricola}) `;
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
