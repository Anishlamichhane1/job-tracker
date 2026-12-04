# JobTrail: interview guide

## 30-second story

"During my own job search I lost track of where I'd applied. I built a Chrome extension that grabs the posting
in one click and a Spring Boot API that tracks each application's status history. That history lets me show
response rates by source. The hard parts were parsing many different job sites, which I solved with JSON-LD
first and CSS selectors as a fallback, and keeping each user's data isolated, which I enforce in every query
and test directly."

## Walk through a request

**"What happens when I click Save this job?"**

1. The popup injects `extractors.js` into the job page with `chrome.scripting.executeScript`, then calls
   `extractJob(document, url)` there. It returns company, title, location, salary, URL and source.
2. The popup shows those fields so I can fix them, then sends `POST /api/applications` with the JWT in the
   `Authorization: Bearer` header.
3. On the server, `JwtAuthFilter` checks the token's signature and expiry and puts the user id from the token
   into Spring Security's context.
4. `ApplicationController` receives the request. `@Valid` checks the body (company and title required, max lengths).
5. `ApplicationService.create` cleans the URL (drops tracking parameters like `utm_source` and `trk`), checks for
   a duplicate for this user, applies the follow-up rule, saves the row, and writes the first `status_changes` row.
6. The extension gets `201 Created`, or `409 Conflict` with `existingId` and shows "Already saved".

## Design decisions (and why)

| Decision | Why |
|---|---|
| Stateless JWT instead of sessions | The extension and the dashboard both just send a header. No server-side session storage, so it scales and works across origins. |
| User id comes only from the token | The request body can be faked; the signed token can't. Every repository method takes `userId`, so there is no "find by id" without the owner. |
| 404 (not 403) for someone else's application | 403 would confirm the id exists. 404 leaks nothing. |
| A separate `status_changes` table | Current status alone can't answer "did this ever reach an interview?" (an application that went Interviewing → Rejected). History can. |
| Flyway migrations + `ddl-auto: validate` | The schema is versioned in Git and reviewed like code. Hibernate only checks that entities match it, it never changes the database. |
| Stats calculated in Java (`StatsCalculator`) | One user has at most a few hundred applications, so two queries plus Java code is fast, readable and easy to unit test with a hand-made dataset. With millions of rows I'd move it to SQL aggregates. |
| JSON-LD first in the extractor | Most job boards and applicant tracking systems publish schema.org `JobPosting` data for Google Jobs. One generic parser covers many sites; selectors are only a fallback. |
| Plain HTML/JS dashboard served by Spring Boot | One deploy, no build step. React could be added later. |
| `ProblemDetail` errors from one `@RestControllerAdvice` | Every error has the same JSON shape (RFC 9457), including field-level validation errors. |
| Tests against real PostgreSQL | H2 behaves differently (types, constraints). CI starts a real Postgres container, so tests catch real problems. |

## Security talking points

- Passwords are hashed with **BCrypt** (salted, deliberately slow). Plain passwords are never stored or logged
  (the request records override `toString()` to hide them).
- The JWT secret comes from an environment variable and must be at least 32 characters. It's hashed with SHA-256
  into a 256-bit HMAC key, so any string works.
- Login gives the **same error** for "no such email" and "wrong password", so nobody can check who has an account.
- **CSRF is disabled** because there are no cookies: a malicious site can't make the browser send our token automatically.
- **CORS** allows `chrome-extension://*` plus configured origins only.
- The dashboard sets all job text with `textContent` (never `innerHTML`) and only links `http(s)` URLs, so a
  malicious job title can't inject scripts. CSV export prefixes cells starting with `=`, `+`, `-`, `@` so Excel
  won't run formulas.
- `AuthControllerTest` and `ApplicationControllerTest` test missing tokens, tampered tokens and
  **cross-user isolation** (user B gets 404 on every endpoint for user A's application).

## Stats definitions

- **Applied** = the application ever reached APPLIED or a later stage (Interviewing, Offer, Rejected, Ghosted).
- **Response rate** = ever reached Interviewing, Offer or Rejected ÷ applied. (A rejection is still a response.)
- **Interview rate** = ever reached Interviewing or Offer ÷ applied.
- **Days to first response** = date of the first move from APPLIED to a response status − `applied_on`, averaged.
- **Applications per week** = by `applied_on`, weeks starting Monday, last 8 weeks.

## Testing

- **39 backend tests** (JUnit 5 + MockMvc against real PostgreSQL), **~97% line coverage** (JaCoCo).
- **9 extension tests** (`node --test` + jsdom) on saved HTML from a JSON-LD careers page, LinkedIn,
  Indeed, Greenhouse, Lever and a plain fallback page.
- GitHub Actions runs both test suites and a Docker build on every push.

## Questions you might get

**How would you scale this?** Add indexes for new query patterns (there are already `(user_id, status)` and
`(user_id, follow_up_on)`), move stats to SQL aggregates or cache them, run more app instances (stateless JWT
makes that easy), and add a connection pooler.

**What if a JWT is stolen?** It works until it expires (7 days). Improvements: shorter access tokens plus
refresh tokens, a token version column on the user to revoke all tokens, and rate limiting on login.

**Why is the duplicate check in both code and the database?** The code check gives a friendly 409 with the
existing id. The `UNIQUE (user_id, url)` constraint is the real guarantee if two requests arrive at the same moment;
that case is caught and also returned as 409.

**How do you change the schema now?** Add `V2__describe_change.sql`. Flyway runs new files in order on startup and
records them in `flyway_schema_history`. Never edit a migration that already ran.

**Why did you hash the JWT secret?** jjwt needs a key of at least 256 bits. Hashing any secret string with
SHA-256 always gives exactly 256 bits, so config mistakes (like a non-base64 secret) can't break startup.

**What was hard?** Every job site's HTML is different and changes often. Using JSON-LD first means most sites work
without site-specific code, and keeping `extractJob` a pure function made it testable against saved pages.

## Resume bullets (fill in real numbers once people use it)

- Built **JobTrail**, a job application tracker with a **Spring Boot REST API**, PostgreSQL and a **Chrome extension**
  that saves postings from LinkedIn, Indeed and ATS sites in one click, used by **X students** to track **Y+ applications**.
- Secured the API with **JWT auth and BCrypt**, scoped all data per user and wrote **39 JUnit/MockMvc tests**
  (**97% line coverage**) run against real PostgreSQL in **GitHub Actions CI**.
- Built a job-page parser on **schema.org JobPosting JSON-LD** with site-specific fallbacks for LinkedIn, Indeed,
  Greenhouse, Lever and Workday.
- **Containerized** with Docker and docker-compose and deployed for free on **Render + Neon** with Flyway-managed migrations.
- Computed response rate, interview rate and time-to-response from a **status history table**, showing which job sources get replies.
