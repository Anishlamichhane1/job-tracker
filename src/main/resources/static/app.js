// JobTrail dashboard. Plain JavaScript, no build step.
// The JWT is kept in localStorage and sent as "Authorization: Bearer <token>" on every API call.

const STATUSES = ['SAVED', 'APPLIED', 'INTERVIEWING', 'OFFER', 'REJECTED', 'GHOSTED', 'WITHDRAWN'];
const SOURCES = ['LINKEDIN', 'INDEED', 'GREENHOUSE', 'LEVER', 'WORKDAY', 'HANDSHAKE', 'COMPANY_SITE', 'REFERRAL', 'OTHER'];
const PAGE_SIZE = 15;

const state = {
  token: localStorage.getItem('jobtrail.token'),
  page: 0,
  status: '',
  q: '',
  editingId: null,
  registerMode: false,
};

const $ = (id) => document.getElementById(id);

// ---------- API helper ----------

class ApiError extends Error {
  constructor(status, body) {
    super(body?.detail || `Request failed (${status})`);
    this.status = status;
    this.body = body;
  }
}

async function api(path, { method = 'GET', body } = {}) {
  const headers = {};
  if (state.token) headers.Authorization = `Bearer ${state.token}`;
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  const res = await fetch(path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
  if (res.status === 401 && state.token) {
    logout(); // token expired or invalid
    throw new ApiError(401, { detail: 'Please log in again' });
  }
  if (res.status === 204) return null;
  const data = res.headers.get('content-type')?.includes('json') ? await res.json() : null;
  if (!res.ok) throw new ApiError(res.status, data);
  return data;
}

// ---------- small helpers ----------

/** Creates an element. Text is always set with textContent, so job data can never inject HTML. */
function el(tag, props = {}, ...children) {
  const node = document.createElement(tag);
  for (const [key, value] of Object.entries(props)) {
    if (key === 'class') node.className = value;
    else if (key === 'text') node.textContent = value;
    else if (key.startsWith('on')) node.addEventListener(key.slice(2), value);
    else if (key === 'style' || key.includes('-')) node.setAttribute(key, value);
    else node[key] = value;
  }
  for (const child of children) if (child != null) node.append(child);
  return node;
}

const LABELS = { LINKEDIN: 'LinkedIn', COMPANY_SITE: 'Company site' };
const pretty = (s) => (s ? LABELS[s] || s.charAt(0) + s.slice(1).toLowerCase().replace('_', ' ') : '');
const pct = (x) => `${Math.round(x * 100)}%`;
const todayIso = () => new Date().toLocaleDateString('en-CA'); // YYYY-MM-DD in local time
const shortDate = (iso) => (iso ? new Date(iso + 'T00:00').toLocaleDateString(undefined, { month: 'short', day: 'numeric' }) : '');

function fillSelect(select, values, { blank } = {}) {
  select.replaceChildren();
  if (blank) select.append(el('option', { value: '', text: blank }));
  values.forEach((v) => select.append(el('option', { value: v, text: pretty(v) })));
}

/** Only allow http(s) links in the table, so a "javascript:" URL can't run code. */
function safeUrl(url) {
  try {
    const u = new URL(url);
    return u.protocol === 'http:' || u.protocol === 'https:' ? u.href : null;
  } catch {
    return null;
  }
}

// ---------- auth ----------

function showView() {
  $('auth-view').hidden = !!state.token;
  $('app-view').hidden = !state.token;
  if (state.token) loadDashboard();
}

function setRegisterMode(on) {
  state.registerMode = on;
  $('auth-submit').textContent = on ? 'Create account' : 'Log in';
  $('auth-switch-text').textContent = on ? 'Already have an account?' : 'New here?';
  $('auth-switch').textContent = on ? 'Log in' : 'Create an account';
  $('auth-error').textContent = '';
}

async function onAuthSubmit(event) {
  event.preventDefault();
  const form = event.target;
  const body = { email: form.email.value, password: form.password.value };
  $('auth-submit').disabled = true;
  $('auth-error').textContent = '';
  try {
    const data = await api(state.registerMode ? '/api/auth/register' : '/api/auth/login', { method: 'POST', body });
    state.token = data.token;
    localStorage.setItem('jobtrail.token', data.token);
    form.reset();
    showView();
  } catch (err) {
    const fieldErrors = err.body?.errors ? Object.entries(err.body.errors).map(([f, m]) => `${f} ${m}`).join(', ') : '';
    $('auth-error').textContent = fieldErrors || err.message;
  } finally {
    $('auth-submit').disabled = false;
  }
}

function logout() {
  state.token = null;
  localStorage.removeItem('jobtrail.token');
  showView();
}

// ---------- dashboard ----------

async function loadDashboard() {
  try {
    const me = await api('/api/auth/me');
    $('user-email').textContent = me.email;
    await Promise.all([loadStats(), loadFollowUps(), loadTable()]);
  } catch (err) {
    console.error(err);
  }
}

async function loadStats() {
  const s = await api('/api/stats');
  const cards = [
    ['Total', s.total],
    ['Applied', s.applied],
    ['Interviewing', s.byStatus.INTERVIEWING],
    ['Offers', s.byStatus.OFFER],
    ['Response rate', pct(s.responseRate)],
    ['Interview rate', pct(s.interviewRate)],
    ['Avg days to reply', s.averageDaysToFirstResponse ?? '–'],
    ['Follow-ups due', s.followUpsDue],
  ];
  $('stats-cards').replaceChildren(
    ...cards.map(([label, value]) => el('div', { class: 'stat' },
      el('div', { class: 'value', text: String(value) }),
      el('div', { class: 'label', text: label }))));

  // Applications per week: bar height is relative to the busiest week.
  const max = Math.max(1, ...s.perWeek.map((w) => w.count));
  $('week-chart').replaceChildren(...s.perWeek.map((w) => el('div', { class: 'bar', title: `Week of ${w.weekStart}` },
    el('span', { class: 'count', text: w.count ? String(w.count) : '' }),
    el('div', { class: 'fill', style: `height:${(w.count / max) * 100}%` }),
    el('span', { class: 'tick', text: shortDate(w.weekStart) }))));

  // Response rate by source.
  const sources = s.bySource.filter((x) => x.applied > 0);
  $('source-chart').replaceChildren(...(sources.length ? sources.map((x) => el('div', { class: 'hbar' },
    el('span', { text: pretty(x.source) }),
    el('div', { class: 'track' }, el('div', { class: 'fill', style: `width:${x.responseRate * 100}%` })),
    el('span', { class: 'num', text: `${pct(x.responseRate)} of ${x.applied}` })))
    : [el('p', { class: 'muted', text: 'Apply to a few jobs to see which sources reply.' })]));
}

async function loadFollowUps() {
  const due = await api('/api/applications/follow-ups');
  $('followups-card').hidden = due.length === 0;
  $('followups').replaceChildren(...due.map((a) => el('li', {},
    el('span', {}, el('strong', { text: a.company }), ` · ${a.title}`),
    el('span', {},
      el('span', { class: 'muted', text: `due ${shortDate(a.followUpOn)}  ` }),
      el('button', { type: 'button', class: 'link', text: 'Open', onclick: () => openEditor(a) })))));
}

async function loadTable() {
  const params = new URLSearchParams({ page: state.page, size: PAGE_SIZE });
  if (state.status) params.set('status', state.status);
  if (state.q) params.set('q', state.q);
  const data = await api(`/api/applications?${params}`);
  const today = todayIso();

  $('rows').replaceChildren(...data.content.map((a) => {
    const link = safeUrl(a.url);
    const statusSelect = el('select', { class: 'status', 'aria-label': 'Status' });
    fillSelect(statusSelect, STATUSES);
    statusSelect.value = a.status;
    statusSelect.style.setProperty('--c', `var(--${a.status})`);
    statusSelect.addEventListener('change', () => changeStatus(a.id, statusSelect.value));

    const isDue = a.followUpOn && a.followUpOn <= today && (a.status === 'APPLIED' || a.status === 'INTERVIEWING');
    return el('tr', { class: isDue ? 'due' : '' },
      el('td', { class: 'wrap' }, el('strong', { text: a.company })),
      el('td', { class: 'wrap' }, link ? el('a', { href: link, target: '_blank', rel: 'noopener', text: a.title }) : a.title),
      el('td', { text: a.location || '' }),
      el('td', { text: pretty(a.source) }),
      el('td', {}, statusSelect),
      el('td', { text: shortDate(a.appliedOn) }),
      el('td', { text: shortDate(a.followUpOn) }),
      el('td', {}, el('button', { type: 'button', text: 'Edit', onclick: () => openEditor(a) })));
  }));

  $('empty').hidden = data.totalElements > 0;
  $('page-info').textContent = data.totalPages > 1 ? `Page ${data.page + 1} of ${data.totalPages}` : '';
  $('prev-page').disabled = data.page === 0;
  $('next-page').disabled = data.page + 1 >= data.totalPages;
}

async function changeStatus(id, status) {
  try {
    await api(`/api/applications/${id}/status`, { method: 'PATCH', body: { status } });
  } catch (err) {
    alert(err.message);
  }
  await Promise.all([loadStats(), loadFollowUps(), loadTable()]);
}

// ---------- add / edit dialog ----------

async function openEditor(app) {
  const form = $('edit-form');
  form.reset();
  state.editingId = app?.id ?? null;
  $('edit-title').textContent = app ? 'Edit application' : 'Add application';
  $('delete-btn').hidden = !app;
  $('edit-error').textContent = '';
  $('history').replaceChildren();
  // Status changes from this form go through the /status endpoint after saving, so history is recorded.
  form.status.disabled = false;

  for (const field of ['company', 'title', 'location', 'salary', 'url', 'notes', 'appliedOn', 'followUpOn']) {
    form[field].value = app?.[field] ?? '';
  }
  form.source.value = app?.source ?? 'OTHER';
  form.status.value = app?.status ?? 'SAVED';
  $('edit-dialog').showModal();

  if (app) {
    const history = await api(`/api/applications/${app.id}/history`);
    $('history').replaceChildren(el('strong', { text: 'History' }), el('ol', {}, ...history.map((h) =>
      el('li', { text: `${new Date(h.changedAt).toLocaleString()}: ${h.fromStatus ? pretty(h.fromStatus) + ' → ' : 'created as '}${pretty(h.toStatus)}` }))));
  }
}

async function onEditSubmit(event) {
  event.preventDefault();
  const form = event.target;
  const v = (name) => form[name].value.trim();
  const fields = {
    company: v('company'), title: v('title'), location: v('location'), salary: v('salary'),
    url: v('url'), notes: v('notes'), source: form.source.value,
  };
  try {
    if (state.editingId == null) {
      await api('/api/applications', {
        method: 'POST',
        body: { ...fields, status: form.status.value, appliedOn: v('appliedOn') || null, followUpOn: v('followUpOn') || null },
      });
    } else {
      const id = state.editingId;
      await api(`/api/applications/${id}`, {
        method: 'PATCH',
        body: {
          ...fields,
          appliedOn: v('appliedOn') || null, clearAppliedOn: !v('appliedOn'),
          followUpOn: v('followUpOn') || null, clearFollowUpOn: !v('followUpOn'),
        },
      });
      await api(`/api/applications/${id}/status`, { method: 'PATCH', body: { status: form.status.value } });
    }
    $('edit-dialog').close();
    await Promise.all([loadStats(), loadFollowUps(), loadTable()]);
  } catch (err) {
    if (err.status === 409 && err.body?.existingId) {
      $('edit-error').textContent = 'You already saved this job (same posting URL).';
    } else if (err.body?.errors) {
      $('edit-error').textContent = Object.entries(err.body.errors).map(([f, m]) => `${f}: ${m}`).join(', ');
    } else {
      $('edit-error').textContent = err.message;
    }
  }
}

async function onDelete() {
  if (!state.editingId || !confirm('Delete this application? This cannot be undone.')) return;
  await api(`/api/applications/${state.editingId}`, { method: 'DELETE' });
  $('edit-dialog').close();
  await Promise.all([loadStats(), loadFollowUps(), loadTable()]);
}

async function exportCsv() {
  // A plain link can't send the Authorization header, so fetch the file and download it as a blob.
  const res = await fetch('/api/applications/export.csv', { headers: { Authorization: `Bearer ${state.token}` } });
  if (!res.ok) return alert('Export failed');
  const url = URL.createObjectURL(await res.blob());
  el('a', { href: url, download: `jobtrail-${todayIso()}.csv` }).click();
  URL.revokeObjectURL(url);
}

// ---------- wire up events ----------

function debounce(fn, ms) {
  let timer;
  return (...args) => { clearTimeout(timer); timer = setTimeout(() => fn(...args), ms); };
}

fillSelect($('status-filter'), STATUSES, { blank: 'All statuses' });
fillSelect($('edit-form').source, SOURCES);
fillSelect($('edit-form').status, STATUSES);

$('auth-form').addEventListener('submit', onAuthSubmit);
$('auth-switch').addEventListener('click', () => setRegisterMode(!state.registerMode));
$('logout-btn').addEventListener('click', logout);
$('export-btn').addEventListener('click', exportCsv);
$('add-btn').addEventListener('click', () => openEditor(null));
$('edit-form').addEventListener('submit', onEditSubmit);
$('cancel-btn').addEventListener('click', () => $('edit-dialog').close());
$('delete-btn').addEventListener('click', onDelete);
$('status-filter').addEventListener('change', (e) => { state.status = e.target.value; state.page = 0; loadTable(); });
$('search').addEventListener('input', debounce((e) => { state.q = e.target.value.trim(); state.page = 0; loadTable(); }, 300));
$('prev-page').addEventListener('click', () => { state.page--; loadTable(); });
$('next-page').addEventListener('click', () => { state.page++; loadTable(); });

showView();
