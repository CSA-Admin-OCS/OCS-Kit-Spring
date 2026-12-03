# Changelog

All notable changes to the OCS-in-a-Kit Spring backend, newest first. Dates are year-month-day. **Breaking** marks a change that may need action when you update. This file is also shown on your site at `/changelog`.

## Unreleased · 2026-12-02 · Business and Education site APIs

Areas: API, Database, Interface

The Business and Education sites can now use this backend as well as the Flask one: the same requests, the same answers.

### Added

- `GET /api/kit/brand` (public) and `PUT` / `DELETE /api/kit/admin/brand` (admin): the organization's name, tagline, welcome text, logo and hero image that the sites show.
- A shared calendar for events: `GET /api/calendar/events?start=&end=`, `POST /api/calendar/events`, and `PUT` / `DELETE /api/calendar/events/{id}` for the event's author, staff or an admin. Part of the Calendar feature.
- Usage for Analytics: `POST /api/usage/track` records the pages people open, and `GET /api/usage/summary?days=` gives staff and admins totals, a day-by-day series, top pages and the most active people.
- Resumes: `GET`, `PUT` and `DELETE /api/resume` for your own, `GET /api/resume/people` and `GET /api/resume/{uid}` to read others. Part of the Resume builder feature.
- New tables (`brand_setting`, `team_calendar_events`, `usage_events`, `member_resumes`) are created on first use, so an existing database needs no rebuild.
- A new look for the admin pages, matching the Flask backend: a Home page that introduces the backend, a Q&A page, this Changelog, light and dark mode with a switch in the navbar, and the OCS-in-a-Kit Backend logo.

### Changed

- The Home page, Q&A, Changelog, the login page's styles and images open without signing in.
- The classroom calendar keeps its routes. Its plain `GET /api/calendar/events` still answers when no `start` is given, and `/api/resume/me` is unchanged.

## Unreleased · 2026-11-02 · Switch kits at runtime

Areas: Administration, Deployment, Database

### Added

- An admin can apply a whole kit preset at runtime with `PUT /api/kit/admin/kit`, and go back to the server's `KIT` and `FEATURES` with `DELETE /api/kit/admin/kit`. Accounts and data are never changed by a switch.
- Production images: a multi-stage build on a Java runtime, a non-root user and health checks.
- Configurable login cookie names, upload folder and code runner mode.
- Notes are seeded when the Social feature is turned on at runtime.

### Changed

- If the stored kit and overrides cannot be read, only the always-on features run until the database recovers, instead of guessing.
- An optional feature whose startup work fails no longer stops the site from starting.
- Shutdown backups of each endpoint are written under `volumes/backups`.
- The optional extra admin is created only when `MY_PASSWORD` is set.

## v0.2.0 · 2026-10-26 · Kits, features and roles

Areas: Administration, Security, API

### Added

- A feature catalog, `kits/catalog.json`, that maps every package and URL to a feature. A feature that is off answers 404, and its jobs, startup work and seed data do not run.
- `GET /api/kit` (public) and `/api/kit/admin` (admin): the kit, the features that are on, role labels and setup guides.
- Admins can turn features on and off at runtime.
- Roles per kit: seed accounts, the sign-up role and the labels people see (Teacher and Student in Education, Manager and Member in Business).

### Security

- Logged-in users are rate limited per user, and sign-ins per address.
- The password rule is enforced for every way an account is saved.
- CORS comes only from `CORS_ORIGINS`.

### Fixed

- `GET /api/assignments` no longer answers 500.
- The shutdown backup of groups works, and an endpoint that fails is skipped with one log line.

## v0.1.0 · 2026-10-15 · First release

Areas: Deployment

### Added

- The Spring Boot backend of OCS-in-a-Kit as a Docker image: accounts and JWT sign-in, the REST API under `/api`, and admin pages. Names, domains and secrets come from `.env`.
