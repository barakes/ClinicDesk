# ClinicDesk

[![CI](https://github.com/barakes/ClinicDesk/actions/workflows/ci.yml/badge.svg)](https://github.com/barakes/ClinicDesk/actions/workflows/ci.yml)

**Live:** [clinicdesk-8njb.onrender.com](https://clinicdesk-8njb.onrender.com) (in Hebrew; the free server sleeps when unused, so the first sign-in can take up to a minute)

**A personal secretary for private therapists:** the calendar, reminders to patients, and who paid,
in one simple place. Built with a working therapist, for the admin work that takes her time today.

> No clinical information, on purpose: the app knows who, when and how much. Never why, or what happened in a session.

## Status

- [x] Therapist accounts (sign up, sign in, sign out, delete the account and everything under it)
- [x] Patients: name, phone (any Israeli format, kept ready for WhatsApp), price per session
- [x] Calendar: the week Sunday to Friday (one day at a time on a phone); book a session or the same one every week, move it, cancel it or the rest of its weeks. Two sessions never overlap: checked by the server, and by the database itself (a PostgreSQL exclusion constraint)
- [x] Tomorrow's reminders, each a tap away in WhatsApp: the message ready in the therapist's own wording, sent from her own number, marked so no one gets two (a moved session's reminder is due again)
- [x] A link in the reminder for the patient to say they're coming or can't, without signing in: signed with HMAC-SHA256 (nothing stored, can't be guessed or changed into another session's), shows only the time, open until the session starts; wrong links are rate-limited
- [x] Payments: mark a session paid (bit, cash, transfer) from the calendar, or all a patient owes at once; who still owes and how much, with a gentle WhatsApp note; what came in each month. The price paid is kept on the session, so a later change of price doesn't rewrite the past

## Tests

- **Server (JUnit 5 + Testcontainers, 46 tests):** the whole API against a real PostgreSQL: accounts, a therapist
  seeing only her own patients and sessions, overlaps refused (also by the database itself), weekly sessions across
  summer time, reminders, signed answer links (forged and expired ones refused, guessing rate-limited), payments.
- **Page (Vitest, 34 tests):** phones, dates and weeks, the reminder's wording and links, and each page:
  patients, calendar, reminders, the patient's answer page, payments.
- **CI:** GitHub Actions runs both, and builds the page, on every push.

## Deploy

Render: the server as a Docker web service (`backend/`), the page as a static site (`frontend/`, a rewrite of `/*`
to `/index.html` so links like `/c/...` open the app). Neon for PostgreSQL. The server needs `DB_URL`,
`DB_USERNAME`, `DB_PASSWORD`, `LINK_SECRET` (a long random string) and `FRONTEND_ORIGIN`, all set in Render only.

## Stack

**Frontend:** Angular 22, TypeScript, signals, Vitest. **Backend:** Java 25, Spring Boot 4, Spring Data JPA,
Flyway, PostgreSQL, Testcontainers.

## Run it

```bash
cd backend
./gradlew test        # Docker must be running (Testcontainers)
```

To run the server locally with a temporary database in Docker, run `TestClinicdeskApplication` from IntelliJ.

```bash
cd frontend
npm install
npm start             # http://localhost:4200 (calls to /api go to the server on :8080)
npm test
```
