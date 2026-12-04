// Background service worker: once an hour, count follow-ups that are due and show the number
// on the extension icon (the "badge").

importScripts('api.js');

const ALARM = 'check-follow-ups';

async function refreshBadge() {
  const { token } = await getSettings();
  if (!token) {
    await chrome.action.setBadgeText({ text: '' });
    return;
  }
  try {
    const { status, data } = await apiFetch('/api/applications/follow-ups');
    if (status === 401) {
      await chrome.storage.local.remove('token');
      await chrome.action.setBadgeText({ text: '' });
      return;
    }
    if (status === 200 && Array.isArray(data)) {
      await chrome.action.setBadgeBackgroundColor({ color: '#d97706' });
      await chrome.action.setBadgeText({ text: data.length ? String(data.length) : '' });
      await chrome.action.setTitle({
        title: data.length ? `JobTrail: ${data.length} follow-up(s) due` : 'Save this job to JobTrail',
      });
    }
  } catch {
    // Server asleep or offline: try again at the next alarm.
  }
}

chrome.runtime.onInstalled.addListener(() => {
  chrome.alarms.create(ALARM, { periodInMinutes: 60 });
  refreshBadge();
});
chrome.runtime.onStartup.addListener(refreshBadge);
chrome.alarms.onAlarm.addListener((alarm) => {
  if (alarm.name === ALARM) refreshBadge();
});
chrome.runtime.onMessage.addListener((msg) => {
  if (msg?.type === 'refresh-badge') refreshBadge();
});
