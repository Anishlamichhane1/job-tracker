// Popup logic: log in, read the job from the current tab, let the user fix it, then save it.

const SOURCES = ['LINKEDIN', 'INDEED', 'GREENHOUSE', 'LEVER', 'WORKDAY', 'HANDSHAKE', 'COMPANY_SITE', 'REFERRAL', 'OTHER'];
const $ = (id) => document.getElementById(id);

function showMessage(text, kind = '') {
  const node = $('message');
  node.replaceChildren(text instanceof Node ? text : document.createTextNode(text));
  node.className = kind;
}

async function openDashboard(path = '/') {
  const { apiBase } = await getSettings();
  chrome.tabs.create({ url: apiBase + path });
}

function networkErrorText() {
  return 'Could not reach the server. If it is hosted on a free plan it may be waking up: wait 30-60 seconds and try again.';
}

// ---------- login ----------

async function onLogin(event) {
  event.preventDefault();
  const form = event.target;
  const button = form.querySelector('button');
  button.disabled = true;
  showMessage('Logging in…');
  try {
    const { status, data } = await apiFetch('/api/auth/login', {
      method: 'POST',
      body: { email: form.email.value, password: form.password.value },
    });
    if (status !== 200) {
      showMessage(data?.detail || `Login failed (${status})`, 'error');
      return;
    }
    await chrome.storage.local.set({ token: data.token });
    form.reset();
    showMessage('');
    chrome.runtime.sendMessage({ type: 'refresh-badge' }).catch(() => {});
    await showSaveView();
  } catch {
    showMessage(networkErrorText(), 'error');
  } finally {
    button.disabled = false;
  }
}

// ---------- read the job from the page ----------

async function scrapeCurrentTab() {
  const [tab] = await chrome.tabs.query({ active: true, currentWindow: true });
  try {
    // Step 1: load extractors.js into the page. Step 2: call extractJob() there and get the result back.
    await chrome.scripting.executeScript({ target: { tabId: tab.id }, files: ['extractors.js'] });
    const [{ result }] = await chrome.scripting.executeScript({
      target: { tabId: tab.id },
      func: () => extractJob(document, location.href),
    });
    return result;
  } catch {
    // Chrome blocks scripts on pages like chrome:// and the Web Store. Let the user type it in.
    return { title: tab.title || '', company: '', location: '', salary: '', url: tab.url || '', source: 'OTHER', failed: true };
  }
}

async function showSaveView() {
  $('login-view').hidden = true;
  $('save-view').hidden = false;
  const form = $('save-view');
  $('scrape-note').textContent = 'Reading this page…';

  const job = await scrapeCurrentTab();
  for (const key of ['company', 'title', 'location', 'salary', 'url']) form[key].value = job[key] || '';
  form.source.value = SOURCES.includes(job.source) ? job.source : 'OTHER';
  $('scrape-note').textContent = job.failed
    ? 'This page can’t be read automatically. Fill in the details below.'
    : 'Check the details, fix anything that’s off, then save.';
  (form.company.value ? form.title : form.company).focus();
}

// ---------- save ----------

async function onSave(event) {
  event.preventDefault();
  const form = event.target;
  const body = {
    company: form.company.value.trim(),
    title: form.title.value.trim(),
    location: form.location.value.trim(),
    salary: form.salary.value.trim(),
    url: form.url.value.trim(),
    notes: form.notes.value.trim(),
    source: form.source.value,
    status: form.status.value,
  };
  $('save-btn').disabled = true;
  showMessage('Saving…');
  try {
    const { status, data } = await apiFetch('/api/applications', { method: 'POST', body });
    if (status === 201) {
      showMessage('Saved ✓', 'ok');
      $('save-btn').textContent = 'Saved';
      chrome.runtime.sendMessage({ type: 'refresh-badge' }).catch(() => {});
      return; // keep the button disabled so it isn't saved twice
    }
    if (status === 409) {
      const link = Object.assign(document.createElement('a'), { href: '#', textContent: 'Open dashboard' });
      link.addEventListener('click', () => openDashboard());
      const msg = document.createElement('span');
      msg.append('Already saved. ', link);
      showMessage(msg, 'warn');
      return;
    }
    if (status === 401) {
      await chrome.storage.local.remove('token');
      showMessage('Your login expired. Please log in again.', 'error');
      $('save-view').hidden = true;
      $('login-view').hidden = false;
    } else if (status === 400 && data?.errors) {
      showMessage(Object.entries(data.errors).map(([f, m]) => `${f}: ${m}`).join(', '), 'error');
    } else {
      showMessage(data?.detail || `Save failed (${status})`, 'error');
    }
    $('save-btn').disabled = false;
  } catch {
    showMessage(networkErrorText(), 'error');
    $('save-btn').disabled = false;
  }
}

async function logout() {
  await chrome.storage.local.remove('token');
  chrome.action.setBadgeText({ text: '' });
  $('save-view').hidden = true;
  $('login-view').hidden = false;
  showMessage('Logged out.');
}

// ---------- start ----------

async function init() {
  const sourceSelect = $('save-view').source;
  for (const s of SOURCES) {
    const label = { LINKEDIN: 'LinkedIn', COMPANY_SITE: 'Company site' }[s] || s.charAt(0) + s.slice(1).toLowerCase();
    sourceSelect.append(new Option(label, s));
  }
  $('login-view').addEventListener('submit', onLogin);
  $('save-view').addEventListener('submit', onSave);
  $('logout').addEventListener('click', (e) => { e.preventDefault(); logout(); });
  $('open-dashboard').addEventListener('click', (e) => { e.preventDefault(); openDashboard(); });
  document.querySelectorAll('.dashboard-link').forEach((a) => a.addEventListener('click', (e) => { e.preventDefault(); openDashboard(); }));
  document.querySelectorAll('.options-link').forEach((a) => a.addEventListener('click', (e) => { e.preventDefault(); chrome.runtime.openOptionsPage(); }));

  const { token } = await getSettings();
  if (token) {
    await showSaveView();
  } else {
    $('login-view').hidden = false;
  }
}

init();
