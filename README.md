# ClinicDesk

**A personal secretary for private therapists:** the calendar, reminders to patients, and who paid,
in one simple place. Built with a working therapist, for the admin work that takes her time today.

> No clinical information, on purpose: the app knows who, when and how much. Never why, or what happened in a session.

## Status

- [x] Therapist accounts (sign up, sign in, sign out, delete the account and everything under it)
- [x] Patients: name, phone (any Israeli format, kept ready for WhatsApp), price per session
- [ ] Calendar: book, move and cancel appointments
- [ ] Tomorrow's reminders, each a tap away in WhatsApp
- [ ] A link for the patient to confirm or cancel
- [ ] Payments: who paid, who still owes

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
