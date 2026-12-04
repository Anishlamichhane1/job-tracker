// Shared by the popup, the options page and the background worker.
// Settings live in chrome.storage.local: { apiBase, token }.

// The live server. While developing locally, change it in the extension's Options page to http://localhost:8080.
var DEFAULT_API_BASE = 'https://jobtrail-otpk.onrender.com';

async function getSettings() {
  const { apiBase, token } = await chrome.storage.local.get(['apiBase', 'token']);
  return { apiBase: (apiBase || DEFAULT_API_BASE).replace(/\/+$/, ''), token: token || null };
}

/**
 * Calls the JobTrail API. Resolves to { status, data } for any HTTP status, so callers can
 * handle 401 and 409 themselves. Rejects only on network errors (server down or asleep).
 */
async function apiFetch(path, { method = 'GET', body } = {}) {
  const { apiBase, token } = await getSettings();
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  const res = await fetch(apiBase + path, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const isJson = (res.headers.get('content-type') || '').includes('json');
  return { status: res.status, data: isJson ? await res.json() : null };
}
