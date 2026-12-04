# JobTrail

[![CI](https://github.com/Anishlamichhane1/job-tracker/actions/workflows/ci.yml/badge.svg)](https://github.com/Anishlamichhane1/job-tracker/actions/workflows/ci.yml)

A job application tracker with a **Chrome extension** that saves a job posting from LinkedIn, Indeed,
Greenhouse, Lever, Workday or almost any careers page in one click, and a **dashboard** that tracks status,
follow-ups and response rates.

I built it for my own new-grad job search: I kept losing track of where I'd applied and when to follow up.

**Live demo:** https://jobtrail-otpk.onrender.com · **API docs:** https://jobtrail-otpk.onrender.com/swagger-ui.html

> The demo runs on a free server that sleeps after 15 minutes without visitors,
> so the first page load can take up to a minute.

![Dashboard](docs/screenshots/dashboard.png)

## Features

- **One-click save** from the Chrome extension, with a pre-filled form you can fix before saving
- **Smart page reading**: uses the page's schema.org `JobPosting` data first, then site-specific rules, then the page title
- **Duplicate detection**: saving the same posting twice returns `409 Conflict` and the extension says "Already saved"
- **Status pipeline** (Saved → Applied → Interviewing → Offer, or Rejected / Ghosted / Withdrawn) with a full history of every change
- **Automatic follow-ups**: marking a job Applied sets a follow-up 7 days later; the dashboard and extension badge show what's due
- **Stats**: response rate, interview rate, average days to first reply, applications per week and results by source
- **CSV export**
- Each user only ever sees their own data (enforced in every query and tested)

## Tech stack

| Part | Tech |
|---|---|
| Backend | Java 21, Spring Boot 4.1 (Web MVC, Security, Data JPA, Validation, Actuator) |
| Database | PostgreSQL, schema versioned with Flyway migrations |
| Auth | Email + password, BCrypt hashing, stateless JWT (jjwt) |
| API docs | springdoc OpenAPI / Swagger UI |
| Frontend | Plain HTML, CSS and JavaScript served by Spring Boot |
| Extension | Chrome Manifest V3, vanilla JavaScript |
| Tests | JUnit 5 + MockMvc against real PostgreSQL, JaCoCo coverage; extension tests with `node --test` + jsdom |
| DevOps | Multi-stage Dockerfile, docker-compose, GitHub Actions CI, Render + Neon hosting |

## How it works

```
Chrome extension ──┐
                   ├──>  Spring Boot REST API  ──>  PostgreSQL
Web dashboard  ────┘     (JWT auth, /api/...)       (users, job_applications, status_changes)
```

- `src/main/java/com/jobtrail/auth`: register, login, JWT creation and the filter that checks tokens
- `src/main/java/com/jobtrail/application`: job applications CRUD, status changes, follow-ups, CSV export
- `src/main/java/com/jobtrail/stats`: dashboard numbers, calculated from the status history
- `src/main/java/com/jobtrail/common`: one error handler that returns RFC 9457 "problem details" JSON
- `src/main/resources/db/migration`: the database schema (Flyway)
- `src/main/resources/static`: the dashboard
- `extension/`: the Chrome extension

## API

| Method | Path | What it does |
|---|---|---|
| POST | `/api/auth/register` | Create an account, returns `{token, user}` |
| POST | `/api/auth/login` | Log in, returns `{token, user}` |
| GET | `/api/auth/me` | Current user |
| GET | `/api/applications?status=&q=&page=&size=&sort=` | Your applications, filtered and paged |
| POST | `/api/applications` | Save one (`409` + `existingId` if the URL is already saved) |
| GET | `/api/applications/{id}` | One application (`404` if it isn't yours) |
| PATCH | `/api/applications/{id}` | Change some fields |
| PATCH | `/api/applications/{id}/status` | Change status and record it in the history |
| DELETE | `/api/applications/{id}` | Delete |
| GET | `/api/applications/{id}/history` | Status timeline |
| GET | `/api/applications/follow-ups` | Follow-ups due today or overdue |
| GET | `/api/applications/export.csv` | Download everything as CSV |
| GET | `/api/stats` | Dashboard numbers |
| GET | `/actuator/health` | Health check |

All `/api` routes except register and login need an `Authorization: Bearer <token>` header.

## Run it on your computer

**Easiest (needs [Docker Desktop](https://www.docker.com/products/docker-desktop/)):**

```bash
docker compose up --build
```

Then open http://localhost:8080 and create an account.

**From IntelliJ:** start only the database with `docker compose up -d db`, then run `JobTrailApplication`.

**Tests:** with the database running, `./mvnw verify` (Windows: `mvnw.cmd verify`). The coverage report is
written to `target/site/jacoco/index.html`. Extension tests: `cd extension && npm install && npm test`.

## Install the Chrome extension

The extension isn't on the Chrome Web Store yet, so you load it from this repo:

1. Download this repo (green **Code** button → **Download ZIP**) and unzip it.
2. In Chrome, go to `chrome://extensions` and turn on **Developer mode** (top right).
3. Click **Load unpacked** and pick the `extension` folder.
4. Click the puzzle-piece icon in the toolbar and pin **JobTrail**.
5. Right-click the JobTrail icon → **Options**, and set the server address to the live demo URL.
6. Open any job posting, click the JobTrail icon, log in, check the details and click **Save this job**.

![Extension popup](docs/screenshots/popup.png)

## Deploy

See [docs/DEPLOY.md](docs/DEPLOY.md) for free hosting on Render + Neon.

## What I'd add next

Kanban board, CSV import, email reminders for follow-ups, refresh tokens and login rate limiting.
