// Run with:  npm test   (from the extension folder)
// Each test loads a saved HTML snapshot into jsdom (a fake browser document in Node)
// and checks what extractJob() pulls out of it.

const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { JSDOM } = require('jsdom');
const { extractJob, canonicalUrl, salaryText } = require('../extractors.js');

function load(fixture, url) {
  const html = fs.readFileSync(path.join(__dirname, 'fixtures', fixture), 'utf8');
  return new JSDOM(html, { url }).window.document;
}

test('JSON-LD JobPosting on a company site', () => {
  const url = 'https://careers.acme-robotics.com/jobs/123#apply';
  const job = extractJob(load('jsonld-company-site.html', url), url);
  assert.equal(job.title, 'Software Engineer I & Data Tools'); // HTML entity decoded
  assert.equal(job.company, 'Acme Robotics');
  assert.equal(job.location, 'Remote (Austin, TX / Denver, CO)');
  assert.equal(job.salary, '$85,000–$105,000 / year');
  assert.equal(job.source, 'COMPANY_SITE'); // unknown site with JSON-LD
  assert.equal(job.url, 'https://careers.acme-robotics.com/jobs/123'); // #fragment removed
});

test('LinkedIn search page uses selectors and canonical job URL', () => {
  const url = 'https://www.linkedin.com/jobs/search/?currentJobId=4012345678&keywords=java&refId=abc';
  const job = extractJob(load('linkedin.html', url), url);
  assert.equal(job.title, 'Junior Backend Developer');
  assert.equal(job.company, 'Globex Corporation');
  assert.equal(job.location, 'Oklahoma City, OK');
  assert.equal(job.source, 'LINKEDIN');
  assert.equal(job.url, 'https://www.linkedin.com/jobs/view/4012345678');
});

test('Greenhouse board', () => {
  const url = 'https://boards.greenhouse.io/initech/jobs/5550001?gh_src=abc';
  const job = extractJob(load('greenhouse.html', url), url);
  assert.equal(job.title, 'Data Engineer, New Grad');
  assert.equal(job.company, 'Initech');
  assert.equal(job.location, 'Remote - US');
  assert.equal(job.source, 'GREENHOUSE');
});

test('Lever posting', () => {
  const url = 'https://jobs.lever.co/umbrella-labs/0b7f-uuid';
  const job = extractJob(load('lever.html', url), url);
  assert.equal(job.title, 'Associate Software Engineer');
  assert.equal(job.company, 'Umbrella Labs');
  assert.equal(job.location, 'New York, NY');
  assert.equal(job.source, 'LEVER');
});

test('Indeed job page', () => {
  const url = 'https://www.indeed.com/jobs?q=java&vjk=a1b2c3d4';
  const job = extractJob(load('indeed.html', url), url);
  assert.equal(job.title, 'Java Developer');
  assert.equal(job.company, 'Hooli Inc.');
  assert.equal(job.location, 'Tulsa, OK 74103');
  assert.equal(job.url, 'https://www.indeed.com/viewjob?jk=a1b2c3d4');
});

test('falls back to og:title "Title at Company | Site"', () => {
  const url = 'https://www.starkindustries.com/careers/cloud-support';
  const job = extractJob(load('fallback.html', url), url);
  assert.equal(job.title, 'Cloud Support Engineer');
  assert.equal(job.company, 'Stark Industries');
  assert.equal(job.source, 'OTHER');
});

test('empty page returns empty strings, never undefined', () => {
  const url = 'https://example.com/';
  const doc = new JSDOM('<html><head></head><body></body></html>', { url }).window.document;
  const job = extractJob(doc, url);
  for (const key of ['title', 'company', 'location', 'salary']) assert.equal(job[key], '');
});

test('canonicalUrl handles LinkedIn slug URLs and bad input', () => {
  assert.equal(canonicalUrl('https://www.linkedin.com/jobs/view/software-engineer-at-x-4011111111/?trk=abc'),
    'https://www.linkedin.com/jobs/view/4011111111');
  assert.equal(canonicalUrl('not a url'), 'not a url');
});

test('salaryText handles single values and missing data', () => {
  assert.equal(salaryText({ currency: 'USD', value: { value: 30, unitText: 'HOUR' } }), '$30 / hour');
  assert.equal(salaryText(undefined), '');
  assert.equal(salaryText({ currency: 'EUR', value: 50000 }), 'EUR 50,000');
});
