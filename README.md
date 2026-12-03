# OCS Kit: Spring backend

The Spring Boot (Java 21) backend of OCS-in-a-Kit. It stores and serves data for the kit's
Pages site through REST APIs under `/api/**`, handles JWT login, and ships a small admin UI
(Thymeleaf) for managing users and data.

## Install with Docker (recommended)

You need Docker with the compose plugin.

1. Copy the example configuration and fill it in:

   ```bash
   cp .env.example .env
   ```

   At minimum set:

   | Variable | What it is |
   |---|---|
   | `JWT_SECRET` | Signs login tokens. Generate with `openssl rand -base64 48`. |
   | `ADMIN_PASSWORD`, `TEACHER_PASSWORD`, `DEFAULT_PASSWORD` | Passwords for the seeded accounts. 8+ characters with upper, lower, digit and symbol. |
   | `ADMIN_EMAIL` | Contact email; also owns the seeded hall-pass queues. |
   | `SCHOOL_NAME`, `FRONTEND_URL` | Your school's name and the URL of your Pages site. |
   | `CORS_ORIGINS` | Comma-separated origins allowed to call the API (your Pages site). |
   | `COOKIE_DOMAIN` | e.g. `.example.org` when Pages and this API share a parent domain; empty otherwise. |

   Every other variable is optional and documented in `.env.example`. Features that need an
   external service (Gemini, email, S3, ...) turn themselves off when their keys are empty.

2. Start it:

   ```bash
   docker compose up -d --build
   ```

   On the first start the app finds no database in `./volumes`, creates the schema and seeds
   the admin, staff and member accounts plus sample data for the enabled features. Later
   starts reuse the same database.

3. Check it:

   ```bash
   curl http://localhost:8585/api/kit
   curl -i -X POST http://localhost:8585/authenticate \
        -H 'Content-Type: application/json' \
        -d '{"uid":"admin","password":"<ADMIN_PASSWORD>"}'
   ```

   The admin UI is at http://localhost:8585/ (log in with the admin account).

The app refuses to start without `JWT_SECRET`, and the first boot refuses to seed without
the three passwords. Error messages name the missing variable.

### Local HTTP

Browsers drop `Secure` / `SameSite=None` cookies on plain `http://`. When testing on
`localhost` without TLS, uncomment the `jwt.cookie.*` and `server.servlet.session.cookie.*`
lines at the bottom of `.env`.

### Production behind nginx

`deploy/nginx.conf.template` is a reverse-proxy config. Render it with your domain:

```bash
SITE_DOMAIN=api.example.org envsubst '${SITE_DOMAIN}' \
  < deploy/nginx.conf.template > /etc/nginx/sites-available/ocs-spring.conf
```

Then enable it and run `certbot --nginx -d api.example.org`. Port 8585 is the API; 8589 is the
group-chat websocket.

## Choosing a kit

Set `KIT` in `.env` to pick a preset. Every feature's code ships in the image; a disabled
feature answers 404 on its URLs, its scheduled jobs and startup seeders do not run, and its
admin nav links are hidden. Its tables are still created, so turning it on later just works.
`KIT` is only the starting point: an admin can apply another kit at runtime, see
[Switching kits at runtime](#switching-kits-at-runtime).

| Kit | For | Roles (admin / staff / member) |
|---|---|---|
| `vanilla` | A baseline site you can hand to students: accounts, profile, blog and notebooks. | Admin / Editor / User |
| `education` | A full CS classroom. | Admin / Teacher / Student |
| `business` | Organizations without students; everything except classroom features. | Admin / Manager / Member |
| unset | Every feature on (how the platform behaved before kits). Education role names. | Admin / Teacher / Student |

| Feature | Category | Vanilla | Education | Business | Spring packages (under `com.open.spring`) |
|---|---|:-:|:-:|:-:|---|
| `core` (always on) | core | yes | yes | yes | mvc: person, groups, identity, userPreferences, backups, extract, generic, table, S3uploads, dbFix; system, security |
| `lessons` | education |  | yes |  | lessonProgress |
| `code-runner` | general |  | yes |  | javarunner, Make_debugger |
| `assignments` | education |  | yes |  | assignments, grades, gradePrediction, synergy, progressBar, quiz, quests, certificate, teamteach, sprintDates, evaluationAdmin, evaluationStudent, assess, challengeSubmission, onboarding_hacks_rubric |
| `game-engine` | general |  | yes |  | rpg, games, PauseMenu, multiplayer, leaderboard, trains, plant |
| `ai-chatbot` | general |  | yes | yes | geminiChatbotTest, geminiUserPreferences, generator, voice |
| `ai-grading` | education |  | yes |  | geminiFRQgrading, automaticFRQFeedback, chatter (+ `/api/submissions/ai-grade`, `/api/grade-frqs`) |
| `social` | general |  | yes | yes | comment, note, announcement, chat, directmessages, email (+ group chat) |
| `calendar` | general |  | yes | yes | slack |
| `analytics` | general |  | yes | yes | analytics, stats |
| `hallpass` | education |  | yes |  | bathroom, student |
| `finance-sim` | general |  |  |  | bank, crypto, cryptoMining, userStocks, stocksFetch, poker, blackjack, dice, mines, hardAssets |
| `resume` | general |  | yes | yes | resume, resumes |
| `kasm` | general |  |  |  | none (frontend/Flask only) |
| `face-recognition` | general |  |  |  | mortevision (+ `/api/face`) |
| `examples` | general |  |  |  | jokes, greet, factorial, palindrome, Fibonacci, birds, titanic, dataFun, media, profileThymeleaf, hacks, scraper |

The exact URL prefixes per feature are in `src/main/resources/kits/catalog.json`. At startup
the log lists the kit and every feature as `[on ]`/`[off]` with its category, labels and
where the setting came from. `GET /api/kit` (public) returns the same for frontends:

```json
{"kit": "education", "kit_name": "OCS Education", "kit_source": "env", "customized": false, "degraded": false,
 "features": ["core", "lessons", ...],
 "feature_details": [{"id": "core", "name": "Core platform", "category": "core", "labels": [...], "enabled": true}, ...],
 "roles": {"admin": {"label": "Admin"}, "staff": {"label": "Teacher"}, "member": {"label": "Student"}},
 "signup_role": "member"}
```

### Roles

Each kit names the three canonical roles differently and seeds one account per role
(`ADMIN_*`, `TEACHER_*` and `USER_*` in `.env` set the admin, staff and member accounts and
override the kit's default uid/name/email). Internally the roles stay `ROLE_ADMIN`,
`ROLE_TEACHER` (staff) and `ROLE_STUDENT` (member), all with `ROLE_USER`; only the labels
in the admin UI and `/api/kit` change. New sign-ups get the active kit's `signup_role`.
Seed accounts are only created on an empty database, from `KIT`; switching kits later neither
creates nor renames accounts.

### Permissions

[`src/main/resources/permissions.json`](src/main/resources/permissions.json) is the one place that says who may
make each API request. It is the same file format as the Flask backend's `permissions.json`: one flat list per level,
and each entry is `METHOD /route`, written the way the controller maps it (`DELETE /api/person/{id}`).

| Level | Who may make the request |
|-------|--------------------------|
| `public` | Anyone, signed in or not, on purpose (sign-in, sign-up, the kit and its brand) |
| `member` | Any signed-in account (`ROLE_USER` or `ROLE_STUDENT`) |
| `staff` | Staff and admin (`ROLE_TEACHER`, `ROLE_ADMIN`) |
| `admin` | Admin only (`ROLE_ADMIN`) |
| `unreviewed` | Anyone, because it always was open and nobody has decided it should not be. It is a to-do list: move each entry to the level it belongs at. |

- **Levels add up.** Admin may make everything staff may, and staff everything a member may. An account that holds
  several roles gets the highest level they give. A signed-in account with none of those roles (a service account)
  reaches no more than someone who is not signed in.
- **A route in no list is closed.** It is refused for everyone (401 when nobody is signed in, 403 otherwise), and the
  403 names the entry to add, so a new route is never open by accident.
- **The most specific route wins**, as in Spring MVC: a literal route beats one with a `{variable}`, which beats a `**`.
  A trailing slash is a different route.
- **`grants`** lets one authority make one request whatever its level. `POST /api/assignments/auto-create` grants
  `ROLE_ASSIGNMENT_SYNC`, the Pages sync bot, and nothing else.
- **`pinned`** lists requests nobody should be able to change from a website (sign-in), for the permissions page to come.
- **Rules about one record stay in the controller.** "Only the creator may edit" needs the record, and a method's own
  `@PreAuthorize` still applies on top of the file.
- **This covers the JSON API** (`/api/**` and `/authenticate`). The Thymeleaf pages (`/mvc/**`) are still decided by
  `MvcSecurityConfig`.

To add a route, put it under the right level and run `./mvnw test`. `PermissionsFileTest` fails, naming the entry,
when a controller route is not in the file, when an entry matches no route any more, or when a more specific entry
covers a route instead of its own.

## Customizing features

Three layers, later ones win (a kit applied at runtime replaces layers 1 and 2, see
[below](#switching-kits-at-runtime)):

1. `KIT` picks the preset.
2. `FEATURES` in `.env` adjusts it at startup:
   - `FEATURES=+finance-sim,-hallpass` adds/removes relative to the kit;
   - `FEATURES=lessons,code-runner` is an explicit list (core is always added);
   - `FEATURES=*` turns everything on, `FEATURES=*,-face-recognition` everything but one.

   Unknown ids, unknown kits and `-core` stop startup with a message listing valid values.
3. Admins override features at runtime, no restart needed (stored in the `feature_override`
   table). Only `ROLE_ADMIN` may do this; teachers/staff and members get 403.

   ```bash
   TOKEN=...   # the jwt_java_spring cookie from POST /authenticate as an admin
   curl -b "jwt_java_spring=$TOKEN" http://localhost:8585/api/kit/admin          # sources, setup guides, readiness
   curl -b "jwt_java_spring=$TOKEN" -X PUT http://localhost:8585/api/kit/admin/features \
        -H 'Content-Type: application/json' -d '{"features": {"finance-sim": true, "hallpass": false}}'
   curl -b "jwt_java_spring=$TOKEN" -X DELETE http://localhost:8585/api/kit/admin/features/hallpass  # back to KIT/FEATURES
   ```

   `/api/kit/admin` adds, per feature, `source` (`kit`, `env` or `admin`), the setup guide
   (summary, the Spring settings with `configured: true/false` - never their values - steps,
   how to verify) and `ready` (all required settings present). Changes are logged with the
   admin's uid and time. Enabling a feature at runtime seeds its sample data if its tables
   are empty and runs any startup task it skipped. Seeding never creates accounts.

### Switching kits at runtime

An admin can apply a whole kit, so a site started as Vanilla can become Education or Business
and back, then keep customizing. No restart or rebuild, and sessions stay valid.

```bash
curl -b "jwt_java_spring=$TOKEN" -X PUT http://localhost:8585/api/kit/admin/kit \
     -H 'Content-Type: application/json' -d '{"kit": "education"}'    # vanilla, education or business
curl -b "jwt_java_spring=$TOKEN" -X DELETE http://localhost:8585/api/kit/admin/kit   # back to KIT/FEATURES
```

Both are `ROLE_ADMIN` only (401 anonymous, 403 others; an unknown kit is 400) and return the
`/api/kit/admin` payload.

- **PUT** stores the kit in the `active_kit` table with who and when, clears all feature
  overrides, and seeds and starts newly enabled features whose tables are empty.
- **DELETE** forgets the stored kit and all overrides.
- **Precedence**: with a stored kit, its preset then admin overrides; `KIT` and `FEATURES` are
  ignored (though still validated at startup, since DELETE returns to them). Otherwise `KIT`,
  then `FEATURES`, then admin overrides. `core` is always on.
- **Nothing is deleted or changed**: uids and internal roles stay and only labels change. A
  disabled feature answers 404 and keeps its data; its scheduled jobs stop and resume with it.

`GET /api/kit` and `/api/kit/admin` report the effective state: `kit`, `kit_name`, `roles` and
`signup_role` of the active kit, `kit_source` (`admin` stored, `env` from `KIT`, `default` when
`KIT` is unset) and `customized` (features differ from the preset). `/api/kit/admin` adds
`presets`, each kit's name, description, features and role labels from the catalog. Under a
stored kit a feature's `source` is `kit` or, for an override, `admin`.

If the stored settings cannot be read, the site fails closed instead of reviving features an
admin turned off: only `core` is enabled, both endpoints report `degraded: true`,
`/api/kit/admin` adds `degraded_reason`, changes answer 503, and the read is retried every 30
seconds. An empty database is not a failure: `KIT`/`FEATURES` apply.

## Adding a new feature

1. Add the feature id (name, category, labels, setup) and its kit membership to the
   canonical `OCS-Kit/kits/catalog.json`, then run `python3 scripts/sync_kit_catalog.py` here.
2. In `src/main/resources/kits/catalog.json`, fill the feature's `spring` block: its
   `packages` (e.g. `mvc.myfeature`) and the URL `paths` its controllers use
   (e.g. `/api/myfeature`, `/mvc/myfeature`).
3. Put the code in that package. Gating needs no extra code: requests, `@Scheduled` jobs,
   event listeners and `CommandLineRunner` seeders are matched to the feature by package and
   path. Seed sample data in `ModelInit.seeds()` with the entity class, or with a runner in
   the package. Mark schema migrations that must always run with `@KitAlwaysRun`. Gate nav
   links with `th:if="${@kitFeatures.pathEnabled('/mvc/myfeature')}"`.
4. Add each new `/api` route to the right list in `src/main/resources/permissions.json` (see [Permissions](#permissions)).
5. Run `./mvnw test`. `KitCatalogValidationTest` fails if a package or endpoint is not mapped,
   if two features claim the same package or prefix, or if the catalog drifted from the
   canonical one.

## Business and Education site APIs

The Business and Education Pages sites call these endpoints. They have the same paths, JSON
fields, rules and `{"message": "..."}` errors as the Flask backend, so a site can use either
backend. Times are floating ISO 8601 (`2026-12-01T09:30:00`), with no time zone.

| Endpoint | Who | Feature |
|---|---|---|
| `GET /api/kit/brand` | anyone | core |
| `PUT`, `DELETE /api/kit/admin/brand` | admin | core |
| `GET /api/calendar/events?start=&end=`, `POST /api/calendar/events` | signed in | calendar |
| `PUT`, `DELETE /api/calendar/events/{id}` | the event's author, staff, admin | calendar |
| `POST /api/usage/track` | signed in | analytics |
| `GET /api/usage/summary?days=` | staff, admin | analytics |
| `GET`, `PUT`, `DELETE /api/resume`; `GET /api/resume/people`; `GET /api/resume/{uid}` | signed in | resume |

"Staff" is `ROLE_TEACHER`, labelled Teacher in Education and Manager in Business. The
classroom calendar (`mvc/slack`) keeps its own routes. Its plain `GET /api/calendar/events`
still answers when no `start` is given. The older `GET/POST /api/resume/me` is unchanged. The
tables (`brand_setting`, `team_calendar_events`, `usage_events`, `member_resumes`) are created
on first use on a database made before them.

## Backups

On shutdown the server writes a full database export to `volumes/backups/backup_<time>.json`
and per-endpoint exports to `volumes/backups/<endpoint>/`, keeping the latest few of each, so
they survive replacing the container. `backup.base.path` moves the per-endpoint ones.

## Database

- Default: SQLite at `volumes/sqlite.db` (mounted from the host; back up this folder).
- MySQL: set `DB_URL=jdbc:mysql://host:3306/db`, `DB_USERNAME`, `DB_PASSWORD`, and
  `DDL_AUTO=update` for the first boot against an empty database.
- Schema mode: when `DDL_AUTO` is unset, the app uses `update` if the SQLite file does not
  exist yet and `none` otherwise.

Maintenance scripts live in `scripts/` (Python 3; they read `.env`). The main entry point is `python3 scripts/db_migrate.py` with
`status`, `check --live`, `backup`, `init` and `restore` subcommands.

## Develop without Docker

Requires Java 21.

```bash
cp .env.example .env      # set KIT_DEV_MODE=true to run without a JWT_SECRET
./mvnw spring-boot:run    # http://127.0.0.1:8585
./mvnw test
```

## Layout

- `src/main/java/com/open/spring/system/` startup, config, seeding (`ModelInit`)
- `src/main/java/com/open/spring/security/` JWT auth, CORS, cookies
- `src/main/java/com/open/spring/mvc/` one package per feature (entity, repository, API controller)
- `src/main/resources/templates/` admin UI templates
- `runner/` sandboxed Java code runner used by the `code_runner` compose service

## License

MIT, see `LICENSE`. Based on the Open Coding Society project.
