# Rosterly

Rosterly plans shifts and leave for small teams such as a clinic, a shop or a support desk. Managers build the week by role, see where each day is short, copy last week in one click and drag shifts between people; the API refuses schedules that break working-time rules and says why. Employees see their own week, take open shifts for their role and ask for leave; managers approve it knowing exactly which shifts it would leave empty, and see hours and pay against each contract.

- **API:** Java 21, Spring Boot 4, Spring Data JPA, Flyway, PostgreSQL, Spring Security as an OAuth2 resource server
- **Web app:** Angular 22 (standalone components, signals), Vitest
- **Azure:** Container Apps, Static Web Apps, PostgreSQL Flexible Server, Key Vault, Container Registry, Application Insights, Microsoft Entra ID sign-in, all in one Bicep template

> Portfolio project, built with AI-assisted engineering. The demo team and people are made up.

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
| `weekly_hours` | At most 48 hours in an ISO week, counted in the team's time zone |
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

- **No double booking under load.** Every change to a person's schedule first locks their employee row (`SELECT … FOR UPDATE`), so two managers saving overlapping shifts at the same moment can't both succeed. A test fires both requests in parallel and checks that exactly one wins.
- **No lost updates.** Changing a shift needs `If-Match` with the version the client saw; a stale version gets `409`, a missing one `428`. Responses carry the new `ETag`.
- **Leave that would empty shifts.** Approving leave over booked shifts returns `409` listing them. The manager then approves with `unassignShifts: true`, and those shifts become open shifts instead of silently keeping someone who is away.
- **Leave allowance.** Annual leave counts working days (Monday to Friday) against the yearly allowance, split correctly when a request crosses New Year; pending requests count too, so two requests can't overspend.
- **Copying a week safely.** Copying last week re-checks every shift for its person in the new week (leave, rest, weekly hours) and puts any that no longer fit in as open shifts, with the reason, rather than failing or quietly breaking a rule.
- **Open shifts go through the same rules.** Taking an open shift checks the role and every working-time rule, and the shift's version column stops two people taking it at once.
- **An audit trail in plain words.** Every change to shifts and leave writes a line such as "Priya Nair took the open reception shift on Tue 5 Jan, 09:00–17:00", in the same transaction as the change.
- **Errors as RFC 9457 problem details** everywhere, with field errors for invalid bodies.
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

Employees sign in with their work account; their e-mail must match a row in `employees`.

## API

| Method | Path | Who |
|---|---|---|
| GET | `/api/me` | anyone signed in |
| GET | `/api/teams/{id}/employees` | team members |
| GET | `/api/teams/{id}/roster?from=YYYY-MM-DD&days=7` | team members |
| POST | `/api/teams/{id}/shifts` | the team's manager |
| POST | `/api/teams/{id}/shifts/check` | the team's manager |
| PUT | `/api/shifts/{id}` (needs `If-Match`) | the team's manager |
| DELETE | `/api/shifts/{id}` | the team's manager |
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
