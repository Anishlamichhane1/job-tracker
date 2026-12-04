# Deploying JobTrail for free (Render + Neon)

JobTrail runs as one Docker container on **Render** (free web service) and stores data in **Neon**
(free PostgreSQL that doesn't expire, unlike Render's free database which is deleted after 30 days).

## ⚠️ Read first: Render's free hours are shared

Every Render workspace gets **750 free instance hours per month, shared by all free services**.
If you go over, Render **suspends all your free services until next month**, including the task-manager demo.
A service that is asleep doesn't use hours.

The task-manager repo has a keep-alive GitHub Action that pings it every 10 minutes, so it is awake
all the time and uses about 744 of the 750 hours by itself. Pick one of these before deploying JobTrail:

| Option | What you do | Result |
|---|---|---|
| **A. Keep task-manager awake only in the daytime (recommended)** | Change the keep-alive schedule (below) | task-manager stays fast 7 AM to 11 PM Central (~500 h). JobTrail sleeps when idle and uses the rest. Nights: both wake up in about a minute. |
| B. Remove the keep-alive from task-manager | Delete `.github/workflows/keep-alive.yml` in task-manager | Both apps sleep when idle and use very few hours. The first visit to each takes up to a minute. |
| C. Host JobTrail somewhere else | Use another free host that runs Docker | Doesn't touch task-manager, but it's a second platform to learn and set up. |

**Do not add a keep-alive to JobTrail.** Two always-on services need about 1,488 hours.

### Option A: daytime-only keep-alive

In the **task-manager** repo, open `.github/workflows/keep-alive.yml` on GitHub, click the pencil icon, and replace
the `cron` line with:

```yaml
    - cron: "*/10 13-23,0-4 * * *"
```

GitHub uses UTC time, so 13:00 to 04:59 UTC is 7 AM to 11 PM Central (one hour later during daylight saving).
Commit the change. That's about 16 hours a day, or ~500 hours a month.

## 1. Create the database on Neon

1. Go to [neon.tech](https://neon.tech) and log in (the same account you used for task-manager is fine).
2. Click **New Project**. Name it `jobtrail` and pick a region in the US. Click **Create**.
   (If Neon says you've hit the project limit, open your task-manager project instead, go to **Databases** →
   **New database**, and name it `jobtrail`.)
3. On the project dashboard click **Connect**. You'll see a connection string like:
   `postgresql://neondb_owner:AbC123xyz@ep-cool-name-123456.us-east-2.aws.neon.tech/neondb?sslmode=require`
4. Write down three values from it:
   - **Host + database**: the part between `@` and `?`, e.g. `ep-cool-name-123456.us-east-2.aws.neon.tech/neondb`
   - **Username**: the part after `//` and before `:`, e.g. `neondb_owner`
   - **Password**: the part after that `:` and before `@`

You don't create any tables. Flyway creates them automatically the first time the app starts.

## 2. Create the web service on Render

1. Go to [dashboard.render.com](https://dashboard.render.com) → **New +** → **Web Service**.
2. Choose **Build and deploy from a Git repository**, and pick `job-tracker`.
   (If it's not listed, click **Configure account** and give Render access to the repo.)
3. Fill in:
   - **Name**: `jobtrail` (your URL becomes `https://jobtrail-xxxx.onrender.com`)
   - **Region**: the same area as your Neon database (e.g. Ohio for us-east-2)
   - **Branch**: `main`
   - **Runtime / Language**: **Docker** (Render finds the `Dockerfile` by itself)
   - **Instance type**: **Free**
4. Under **Environment Variables**, add:

   | Key | Value |
   |---|---|
   | `SPRING_DATASOURCE_URL` | `jdbc:postgresql://` + your host + database + `?sslmode=require`, e.g. `jdbc:postgresql://ep-cool-name-123456.us-east-2.aws.neon.tech/neondb?sslmode=require` |
   | `SPRING_DATASOURCE_USERNAME` | your Neon username |
   | `SPRING_DATASOURCE_PASSWORD` | your Neon password |
   | `JWT_SECRET` | a random string of **at least 32 characters**. Use a password generator, 40+ characters. Don't reuse the task-manager one. |
   | `APP_TIME_ZONE` | `America/Chicago` |

5. Open **Advanced** and set **Health Check Path** to `/actuator/health`.
6. Click **Create Web Service**. The first build takes 5 to 10 minutes. Wait for **Live** in the log.
7. Open `https://<your-url>/actuator/health`. You should see `{"status":"UP",...}`.
   Then open `https://<your-url>/` and create your account.

You don't need to set `PORT`; Render sets it and the app reads it.

## 3. Point the Chrome extension at the live server

Right-click the JobTrail icon → **Options** → set the server address to `https://<your-url>` → **Save** → log in again from the popup.

## Troubleshooting

| What you see in the Render log | Fix |
|---|---|
| `JWT_SECRET must be at least 32 characters long` | Make `JWT_SECRET` longer. |
| `Connection to localhost:5432 refused` | `SPRING_DATASOURCE_URL` isn't set (check spelling). |
| `password authentication failed` | Username or password is wrong. Copy them again from Neon. |
| `The connection attempt failed` / SSL errors | Make sure the URL starts with `jdbc:postgresql://` and ends with `?sslmode=require`. |
| Out of memory / exited with status 137 | Free instances have 512 MB. The Dockerfile already limits Java's memory; redeploy once. |
| Extension says "Could not reach the server" | The server was asleep. Wait a minute and try again. |
