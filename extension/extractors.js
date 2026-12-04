// Pulls job details out of a job posting page.
//
// The popup injects this file into the current tab, then calls extractJob(document, location.href).
// It's also loaded by Node in test/extractors.test.js, so extractJob must stay a pure function:
// it only reads the document it's given and never touches chrome.* or the network.
//
// Order of attempts:
//   1. schema.org JobPosting JSON-LD (<script type="application/ld+json">) - most job boards have it
//   2. site-specific CSS selectors for LinkedIn, Indeed, Greenhouse, Lever and Workday
//   3. generic fallback: og:title / og:site_name / <title>
// Each step only fills in fields that are still empty.

/* exported extractJob */

// "var" (not const) because the popup may inject this file into the same tab more than once.
var JOB_FIELDS = ['title', 'company', 'location', 'salary'];

function extractJob(doc, pageUrl) {
  const url = canonicalUrl(pageUrl);
  const job = { title: '', company: '', location: '', salary: '', url, source: detectSource(url) };

  const fromLd = fromJsonLd(doc);
  fillBlanks(job, fromLd);
  fillBlanks(job, fromSiteSelectors(doc, url));
  fillBlanks(job, fromMetaTags(doc));

  if (fromLd && job.source === 'OTHER') job.source = 'COMPANY_SITE';
  for (const key of JOB_FIELDS) job[key] = clean(job[key]);
  return job;
}

// ---------- 1. JSON-LD ----------

function fromJsonLd(doc) {
  for (const script of doc.querySelectorAll('script[type="application/ld+json"]')) {
    let data;
    try {
      data = JSON.parse(script.textContent);
    } catch {
      continue; // some sites ship broken JSON; just skip it
    }
    const posting = findJobPosting(data);
    if (posting) {
      return {
        title: decodeEntities(doc, posting.title),
        company: decodeEntities(doc, orgName(posting.hiringOrganization)),
        location: jobLocation(posting),
        salary: salaryText(posting.baseSalary),
      };
    }
  }
  return null;
}

/** JSON-LD can be one object, an array, or wrapped in "@graph". Search all of them. */
function findJobPosting(node) {
  if (!node || typeof node !== 'object') return null;
  if (Array.isArray(node)) {
    for (const item of node) {
      const found = findJobPosting(item);
      if (found) return found;
    }
    return null;
  }
  const type = node['@type'];
  if (type === 'JobPosting' || (Array.isArray(type) && type.includes('JobPosting'))) return node;
  return findJobPosting(node['@graph']);
}

function orgName(org) {
  if (!org) return '';
  if (typeof org === 'string') return org;
  if (Array.isArray(org)) return orgName(org[0]);
  return org.name || '';
}

function jobLocation(posting) {
  const places = [].concat(posting.jobLocation || []);
  const names = places.map((place) => {
    const a = place && place.address;
    if (!a) return '';
    if (typeof a === 'string') return a;
    return [a.addressLocality, a.addressRegion].filter(Boolean).join(', ') || a.addressCountry?.name || a.addressCountry || '';
  }).filter(Boolean);
  const remote = posting.jobLocationType === 'TELECOMMUTE';
  const unique = [...new Set(names)];
  const text = unique.slice(0, 2).join(' / ') + (unique.length > 2 ? ` +${unique.length - 2} more` : '');
  if (remote) return text ? `Remote (${text})` : 'Remote';
  return text;
}

function salaryText(baseSalary) {
  if (!baseSalary || typeof baseSalary !== 'object') return '';
  const v = baseSalary.value;
  const currency = baseSalary.currency || v?.currency || '';
  const symbol = currency === 'USD' ? '$' : currency ? `${currency} ` : '';
  const fmt = (n) => symbol + Number(n).toLocaleString('en-US');
  if (v == null) return '';
  if (typeof v === 'number' || typeof v === 'string') return fmt(v);
  const unit = v.unitText ? ` / ${v.unitText.toLowerCase()}` : '';
  if (v.minValue != null && v.maxValue != null && v.minValue !== v.maxValue) return `${fmt(v.minValue)}–${fmt(v.maxValue)}${unit}`;
  const single = v.value ?? v.minValue ?? v.maxValue;
  return single != null ? fmt(single) + unit : '';
}

// ---------- 2. site-specific selectors ----------

function fromSiteSelectors(doc, url) {
  const host = hostOf(url);
  const text = (...selectors) => {
    for (const s of selectors) {
      const node = doc.querySelector(s);
      const value = node && clean(node.textContent);
      if (value) return value;
    }
    return '';
  };

  if (host.endsWith('linkedin.com')) {
    return {
      title: text('.job-details-jobs-unified-top-card__job-title', '.top-card-layout__title', '.topcard__title', 'h1'),
      company: text('.job-details-jobs-unified-top-card__company-name', '.topcard__org-name-link', '.top-card-layout__second-subline a'),
      location: firstPart(text('.job-details-jobs-unified-top-card__primary-description-container .tvm__text',
        '.job-details-jobs-unified-top-card__bullet', '.topcard__flavor--bullet')),
    };
  }
  if (host.endsWith('indeed.com')) {
    return {
      title: text('[data-testid="jobsearch-JobInfoHeader-title"]', 'h1.jobsearch-JobInfoHeader-title', 'h1')
        .replace(/\s*-\s*job post$/i, ''),
      company: text('[data-testid="inlineHeader-companyName"]', '[data-company-name="true"]'),
      location: text('[data-testid="inlineHeader-companyLocation"]', '[data-testid="job-location"]'),
    };
  }
  if (host.endsWith('greenhouse.io')) {
    return {
      title: text('.job__title h1', '.app-title', 'h1.section-header', 'h1'),
      company: text('.company-name').replace(/^at\s+/i, '') || slugToName(pathPart(url, 0)),
      location: text('.job__location', '.location'),
    };
  }
  if (host.endsWith('lever.co')) {
    return {
      title: text('.posting-headline h2', 'h2'),
      company: (doc.querySelector('.main-header-logo img')?.getAttribute('alt') || '').replace(/\s*logo$/i, '')
        || slugToName(pathPart(url, 0)),
      location: text('.posting-categories .location', '.posting-category.location'),
    };
  }
  if (host.includes('myworkdayjobs.com')) {
    return {
      title: text('[data-automation-id="jobPostingHeader"]', 'h2'),
      company: slugToName(host.split('.')[0]),
      location: text('[data-automation-id="locations"] dd', '[data-automation-id="locations"]').replace(/^locations\s*/i, ''),
    };
  }
  return null;
}

// ---------- 3. generic fallback ----------

function fromMetaTags(doc) {
  const meta = (name) => doc.querySelector(`meta[property="${name}"], meta[name="${name}"]`)?.getAttribute('content') || '';
  let title = meta('og:title') || doc.title || '';
  let company = meta('og:site_name');

  // Strip a trailing " | Site name" and split "Job title at Company" / "Job title - Company".
  title = title.replace(/\s+[|·–—]\s+[^|·–—]*$/, '');
  const at = title.match(/^(.+?)\s+at\s+(.+)$/i);
  const dash = title.match(/^(.+?)\s+-\s+(.+)$/);
  if (at) {
    title = at[1];
    company = company || at[2];
  } else if (dash && !company) {
    title = dash[1];
    company = dash[2];
  }
  return { title, company };
}

// ---------- helpers ----------

/** Turns search-page URLs into the job's own URL so the duplicate check works. */
function canonicalUrl(pageUrl) {
  let u;
  try {
    u = new URL(pageUrl);
  } catch {
    return pageUrl || '';
  }
  u.hash = '';
  const host = u.hostname;
  if (host.endsWith('linkedin.com')) {
    const id = u.pathname.match(/\/jobs\/view\/(?:[^/]*-)?(\d+)/)?.[1] || u.searchParams.get('currentJobId');
    if (id) return `https://www.linkedin.com/jobs/view/${id}`;
  }
  if (host.endsWith('indeed.com')) {
    const jk = u.searchParams.get('jk') || u.searchParams.get('vjk');
    if (jk) return `https://${host}/viewjob?jk=${encodeURIComponent(jk)}`;
  }
  return u.href;
}

function detectSource(url) {
  const host = hostOf(url);
  if (host.endsWith('linkedin.com')) return 'LINKEDIN';
  if (host.endsWith('indeed.com')) return 'INDEED';
  if (host.endsWith('greenhouse.io')) return 'GREENHOUSE';
  if (host.endsWith('lever.co')) return 'LEVER';
  if (host.includes('myworkdayjobs.com')) return 'WORKDAY';
  if (host.endsWith('joinhandshake.com')) return 'HANDSHAKE';
  return 'OTHER';
}

function fillBlanks(target, source) {
  if (!source) return;
  for (const key of JOB_FIELDS) {
    if (!clean(target[key]) && clean(source[key])) target[key] = source[key];
  }
}

function clean(value) {
  return typeof value === 'string' ? value.replace(/\s+/g, ' ').trim() : '';
}

/** Turns "&amp;" into "&" without running any HTML (a <textarea> never executes its content). */
function decodeEntities(doc, value) {
  if (typeof value !== 'string' || !value.includes('&')) return value || '';
  const textarea = doc.createElement('textarea');
  textarea.innerHTML = value;
  return textarea.value;
}

function hostOf(url) {
  try {
    return new URL(url).hostname.toLowerCase();
  } catch {
    return '';
  }
}

function pathPart(url, index) {
  try {
    return new URL(url).pathname.split('/').filter(Boolean)[index] || '';
  } catch {
    return '';
  }
}

/** "acme-robotics" -> "Acme Robotics" */
function slugToName(slug) {
  return (slug || '').split(/[-_]/).filter(Boolean).map((w) => w.charAt(0).toUpperCase() + w.slice(1)).join(' ');
}

function firstPart(text) {
  return text.split('·')[0].trim();
}

// Let Node tests import this file. In the browser, "module" doesn't exist and this is skipped.
if (typeof module !== 'undefined' && module.exports) {
  module.exports = { extractJob, canonicalUrl, detectSource, salaryText };
}
