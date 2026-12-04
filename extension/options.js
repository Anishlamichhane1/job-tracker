// Options page: choose which JobTrail server the extension talks to.

const form = document.getElementById('options-form');
const message = document.getElementById('message');

getSettings().then(({ apiBase }) => { form.apiBase.value = apiBase; });

form.addEventListener('submit', async (event) => {
  event.preventDefault();
  const apiBase = form.apiBase.value.trim().replace(/\/+$/, '');
  const { apiBase: previous } = await getSettings();
  // A token from one server is useless on another, so log out when the server changes.
  if (apiBase !== previous) await chrome.storage.local.remove('token');
  await chrome.storage.local.set({ apiBase });
  message.textContent = apiBase !== previous ? 'Saved. Open the popup to log in to the new server.' : 'Saved.';
  message.className = 'ok';
});
