<div align="center">

# Rosterly

**Shift and leave planning for small teams: Spring Boot API with working-time rules, an Angular rota app, and Azure infrastructure as code.**

<p><a href="https://csjony.github.io/rosterly/app/"><img alt="Open the app" src="https://img.shields.io/badge/App-open%20now-0f766e?style=for-the-badge"></a>
<a href="https://rosterly-demo.onrender.com/"><img alt="Live server" src="https://img.shields.io/badge/Live%20server-may%20take%20a%20minute%20to%20wake-1e293b?style=for-the-badge"></a>
<a href="https://csjony.github.io/rosterly/"><img alt="Tour" src="https://img.shields.io/badge/Tour-screenshots-475569?style=for-the-badge"></a></p>

<sub>The app link opens at once with data recorded from the real server in CI. The live server saves changes too; it sleeps when idle, so its first visit can take up to a minute.</sub>

<p><a href="https://github.com/csjony/rosterly/actions/workflows/ci.yml"><img alt="CI" src="https://github.com/csjony/rosterly/actions/workflows/ci.yml/badge.svg"></a>
<a href="https://github.com/csjony/rosterly/actions/workflows/pages.yml"><img alt="Demo site build" src="https://github.com/csjony/rosterly/actions/workflows/pages.yml/badge.svg"></a><br>
<img alt="Java 21" src="https://img.shields.io/badge/Java%2021-ED8B00?style=flat-square&logo=openjdk&logoColor=white">
<img alt="Spring Boot 4" src="https://img.shields.io/badge/Spring%20Boot%204-6DB33F?style=flat-square&logo=springboot&logoColor=white">
<img alt="Angular" src="https://img.shields.io/badge/Angular-DD0031?style=flat-square&logo=angular&logoColor=white">
<img alt="PostgreSQL" src="https://img.shields.io/badge/PostgreSQL-4169E1?style=flat-square&logo=postgresql&logoColor=white">
<img alt="Flyway" src="https://img.shields.io/badge/Flyway-CC0200?style=flat-square&logo=flyway&logoColor=white">
<img alt="Azure Bicep" src="https://img.shields.io/badge/Azure%20Bicep-0078D4?style=flat-square">
<img alt="license MIT" src="https://img.shields.io/badge/license%20MIT-64748b?style=flat-square"></p>

</div>

> Portfolio project, built with AI-assisted engineering.

![Rosterly walkthrough: the week, coverage, editing a shift, leave approvals, my week and hours](docs/walkthrough.gif)

The live app runs on a free server that sleeps when idle, so the first visit can take about a minute; the data is made up and resets when it restarts. The demo site opens instantly: screenshots CI takes of the running app on every push.

## For reviewers

**What it shows, in 30 seconds**

- Working-time rules as pure, tested Java (shift length, overlaps, rest between shifts), returning readable reasons.
- A layered Spring Boot API: JPA entities, services, DTOs, Flyway migrations and Spring Security as an OAuth2 resource server.
- A modern Angular front end with standalone components and signals, with Vitest specs.
- Azure Container Apps, Static Web Apps, PostgreSQL, Key Vault and Entra ID sign-in in one Bicep template.

**Code worth reading**

| File | Why |
| --- | --- |
| [`backend/src/main/java/com/rosterly/rules/RosterRules.java`](backend/src/main/java/com/rosterly/rules/RosterRules.java) | Working-time rules as pure functions |
| [`backend/src/test/java/com/rosterly/rules/RosterRulesTest.java`](backend/src/test/java/com/rosterly/rules/RosterRulesTest.java) | Unit tests for every rule |
| [`backend/src/main/java/com/rosterly/service/PlanningService.java`](backend/src/main/java/com/rosterly/service/PlanningService.java) | Copying weeks and planning cover |
| [`backend/src/main/java/com/rosterly/service/AccountLink.java`](backend/src/main/java/com/rosterly/service/AccountLink.java) | Tying an Entra ID account to a person, without trusting an e-mail claim |
| [`backend/src/test/java/com/rosterly/api/PrivacyAndRacesTest.java`](backend/src/test/java/com/rosterly/api/PrivacyAndRacesTest.java) | What colleagues may see, and parallel requests for the same day, allowance or week |
| [`backend/src/main/java/com/rosterly/security/SecurityConfig.java`](backend/src/main/java/com/rosterly/security/SecurityConfig.java) | OAuth2 resource server setup |
| [`frontend/src/app/core/grid.ts`](frontend/src/app/core/grid.ts) | The rota grid's logic, tested in grid.spec.ts |

## Demo

**[Open the live app](https://rosterly-demo.onrender.com/)**: runs on a free server that sleeps when idle, so the first visit can take about a minute. The data is made up and resets when it restarts.

**[See Rosterly in action](https://csjony.github.io/rosterly/)**: screenshots of every screen, taken by CI from the running app on every push.

[![The rota](https://csjony.github.io/rosterly/shots/week.png)](https://csjony.github.io/rosterly/)

Things to try in the live app: sign in as Morgan (the manager) and drag a shift to someone else, open the week after next and copy last week into it, or approve a leave request and watch its shifts turn open. Then sign in as a receptionist and take an open shift.

The demo runs as one container (`demo.Dockerfile`): the Angular app built into the Spring Boot jar and the `demo` profile, which loads Harbour Street Clinic (a manager and 13 people across reception, nurses, doctors and healthcare assistants, each with a contract and pay rate), builds last week, this week and next week shift by shift for the right role and fairly against contracts, with every shift passing the rules and any slot nobody can take left open. Someone is off sick today, leave is booked and waiting for approval, and the week after next is left empty to try "copy last week". It offers one-click sign-in as any demo person. It reloads that data at every start and fits a 512 MB free instance. With `NEON_URL` (a Neon connection string) and `DEMO_DB` it builds the JDBC settings itself.

## What it does

| | Employees | Managers |
|---|---|---|
| Today | Their next shifts, hours against contract, open shifts they could take | Who's on now, open shifts and short days, leave to decide, hours and pay |
| Rota | See the team's week by role and who is on leave, in the team's time zone | Add, edit, drag and delete shifts; rules checked as they type; copy last week |
| Open shifts | Take one for their own role, if the rules allow | Leave a slot open; it shows to everyone in the role |
| Leave | Ask for annual, sick or unpaid leave; see the balance left; cancel | Approve or reject with a note |
| Coverage | See how many people each role has each day | A heatmap of days that are short |
| Hours and cost | | Rostered hours against each contract, and the week's pay |
| Activity | Every change to the rota and to leave | The same |

### Rules the API enforces

Checked on every create or change, with a stable code and a sentence for each problem:

| Code | Rule (EU Working Time Directive defaults, set per team) |
|---|---|
| `overlap` | A person can't be on two shifts at once |
| `rest_too_short` | At least 11 hours between shifts, before and after |
| `weekly_hours` | At most 48 hours in an ISO week, counted in the team's time zone; a night from Sunday into Monday counts in both weeks |
| `shift_too_long` | At most 12 hours per shift |
| `on_leave` | No shifts on approved leave days |

```json
{
  "status": 422,
  "detail": "Priya Nair can't take this shift",
  "violations": [
    { "code": "rest_too_short", "message": "Only 8h rest next to the shift starting Tue 5 Jan 09:00; at least 11h is required." }
  ]
}
```

The rules are plain functions ([RosterRules.java](backend/src/main/java/com/rosterly/rules/RosterRules.java)) with their own unit tests, including shifts across midnight and the daylight saving change. `POST /api/teams/{id}/shifts/check` runs them without saving, which is how the web app warns while the manager is still typing.

### Details that matter in production

- **No double booking under load.** Every change to a person's schedule first locks their employee row (`SELECT … FOR UPDATE`), so two managers saving overlapping shifts at the same moment can't both succeed. Asking for and approving leave take the same lock, so a shift given out while leave is being approved can't stay with someone who is away, and copying a week locks the team. Tests fire the requests in parallel.
- **No lost updates.** Changing or deleting a shift needs `If-Match` with the version the client saw; a stale version gets `409`, a missing one `428`. Responses carry the new `ETag`.
- **Leave that would empty shifts.** Approving leave over booked shifts returns `409` listing them. The manager then approves with `unassignShifts: true`, and those shifts become open shifts instead of silently keeping someone who is away.
- **Leave allowance.** Annual leave counts working days (Monday to Friday, less the days the team is closed, such as bank holidays) against the yearly allowance, split correctly when a request crosses New Year; pending requests count too, so two requests can't overspend.
- **Copying a week safely.** Copying last week re-checks every shift for its person in the new week (leave, rest, weekly hours) and puts any that no longer fit in as open shifts, with the reason, rather than failing or quietly breaking a rule.
- **Open shifts go through the same rules.** Taking an open shift checks the role and every working-time rule, and the shift's version column stops two people taking it at once.
- **Why someone is away stays private.** Colleagues see who is on leave and when. The kind of leave, the reason and the manager's note go only to that person and the manager, and the team's activity feed says "leave" whatever the kind.
- **An audit trail in plain words.** Every change to shifts and leave writes a line such as "Priya Nair took the open reception shift on Tue 5 Jan, 09:00–17:00", in the same transaction as the change.
- **Errors as RFC 9457 problem details** everywhere, with field errors for invalid bodies.
- **A person is an account, not an e-mail address.** The first Entra ID sign-in matches the account's sign-in name to an employee and stores the account's object id; from then on only that id counts. A renamed account keeps its person, a reused address doesn't inherit one, and the token's `email` claim, which people can edit, is never read.
- **Access from the roster, not the token.** The token proves who you are (Microsoft Entra ID in Azure); whether you can approve leave comes from the employees table, so access follows the team without configuring app roles.

## Run it locally

Needs Docker, Java 21 and Node 22.

```bash
docker compose up -d            # PostgreSQL + the API with demo data on :8080
cd frontend && npm ci && npm start   # web app on http://localhost:4200
```

Sign in as any demo person (Morgan is the manager). Local sign-in uses `/dev/token`, which exists only with the `dev` profile and is never deployed. API docs: http://localhost:8080/swagger-ui.html

## Tests

```bash
cd backend && mvn verify                 # rules, and the API against real PostgreSQL (Testcontainers), including the demo data
cd frontend && npx ng test --watch=false # time zone helpers, formatting, week grid, approvals page
```

CI runs both, validates and lints the Bicep template, builds the API image and checks it starts against PostgreSQL and answers a signed-in request.

## Deploy to Azure

[infra/main.bicep](infra/main.bicep) creates:

- **Container Apps** for the API, scaling from 0 to 3 replicas on HTTP load, with liveness and readiness probes on Spring Boot's health groups
- **Static Web Apps** (Standard) for the Angular app, with the API linked at `/api` so the browser talks to one origin
- **PostgreSQL Flexible Server** (Burstable B1ms, TLS required)
- **Key Vault** holding the database password, read by the API through a managed identity
- **Container Registry** with pull access through the same managed identity, so no registry password exists
- **Log Analytics and Application Insights**, fed by the Azure Monitor Java agent baked into the image

[.github/workflows/deploy.yml](.github/workflows/deploy.yml) is a manual workflow that signs in to Azure with OpenID Connect (no stored keys), applies the template, builds the image in the registry, rolls it out and publishes the web app.

Before the first deploy, register two apps in Microsoft Entra ID (the API, exposing a scope, and the web app as a single-page application), then set:

- `infra/main.bicepparam`: tenant ID and the API's audience
- `frontend/public/config.json`: `{ "auth": "entra", "clientId": "…", "tenantId": "…", "apiScope": "api://…/access" }`
- repository secrets `AZURE_CLIENT_ID`, `AZURE_TENANT_ID`, `AZURE_SUBSCRIPTION_ID`, `DB_ADMIN_PASSWORD` and the variable `AZURE_RESOURCE_GROUP`

Employees sign in with their work account; the first time, its sign-in name must match an e-mail in `employees`.

The template favours a small bill over a closed network. Before real staff data goes in, I would give the API its own database role instead of the administrator's, and put PostgreSQL and Key Vault on a private network.

## API

| Method | Path | Who |
|---|---|---|
| GET | `/api/me` | anyone signed in |
| GET | `/api/teams/{id}/employees` | team members |
| GET | `/api/teams/{id}/roster?from=YYYY-MM-DD&days=7` | team members |
| POST | `/api/teams/{id}/shifts` | the team's manager |
| POST | `/api/teams/{id}/shifts/check` | the team's manager |
| PUT | `/api/shifts/{id}` (needs `If-Match`) | the team's manager |
| DELETE | `/api/shifts/{id}` (needs `If-Match`) | the team's manager |
| GET | `/api/teams/{id}/coverage?week=YYYY-MM-DD` | team members |
| POST | `/api/leave` | anyone, for themselves |
| GET | `/api/leave/mine`, `/api/leave/balance?year=` | anyone, for themselves |
| GET | `/api/teams/{id}/leave/pending` | the team's manager |
| POST | `/api/leave/{id}/approve`, `/reject` | the team's manager |
| POST | `/api/leave/{id}/cancel` | the person who asked |
| POST | `/api/shifts/{id}/claim` | anyone, for an open shift in their role |
| POST | `/api/teams/{id}/roster/copy` (`from`, `to` Mondays) | the team's manager |
| GET | `/api/teams/{id}/dashboard` | the team's manager |
| GET | `/api/teams/{id}/hours?week=YYYY-MM-DD` | the team's manager |
| GET | `/api/teams/{id}/activity` | team members |
| GET | `/api/me/overview` | anyone, for themselves |

## Layout

```
backend/    Spring Boot API (rules/, domain/, service/, web/, security/), Flyway migrations
frontend/   Angular app (core/ for API, auth, time zone helpers; pages/)
infra/      Bicep template and parameters
```

## License

MIT
