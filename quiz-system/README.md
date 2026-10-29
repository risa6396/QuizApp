# Real-Time Multiplayer Quiz System

A Spring Boot backend (+ a plain-JS test client) for a live, room-based multiplayer
quiz: a host creates a room, players join with a 6-character code, everyone answers
questions simultaneously against a shared timer, and the leaderboard updates live.

## Creating quiz content

## Accounts, roles, and quiz visibility

- **Real login**: `index.html` is now a register/login page. `POST
  /api/auth/register` takes `{ username, password, role }` (`HOST` or
  `PLAYER`), hashes the password with BCrypt (`spring-security-crypto`), and
  rejects duplicate usernames. `POST /api/auth/login` verifies credentials.
  There's no session/token — the client just holds the returned
  `{id, username, role}` in `sessionStorage` for the rest of the visit; swap
  in Spring Security + JWT if this ever needs to be internet-facing.
- **Role gating**: only accounts registered as `HOST` can create a room
  (`GameEngineService.createRoom` returns 403 otherwise); `host.html` also
  checks this client-side and shows a plain-language warning instead of
  letting the request fail. A `HOST` can still join rooms as a player (e.g.
  to test their own quiz) — role isn't a hard wall, just a landing-page
  default and a creation-time gate.
- **Quiz visibility**: every quiz has an owner (nullable — the built-in demo
  quiz has none, and is visible to everyone) and a `publicQuiz` flag. `GET
  /api/quizzes?userId=` returns only what that host may use: public quizzes,
  the ownerless demo quiz, and their own private ones — never another host's
  private quiz. Both quiz-creation paths (`create-quiz.html`, manual and
  Excel/CSV import) have a "Make this quiz public" checkbox.
- **Waiting room roster**: `waiting.html` fetches `GET
  /api/rooms/{code}/players` on load so a player sees everyone already in
  the room immediately, rather than only finding out about existing players
  when someone *new* joins after them (the live broadcast alone only reaches
  people already connected at that moment).


Two ways to build a quiz, both from **create-quiz.html**:

1. **Manual Entry** — a dynamic form: set a title/description, then add as
   many question blocks as you like (text, 4 options, correct answer, points,
   time limit), each removable. Saves via `POST /api/quizzes`.
2. **Import from Excel/CSV** — upload a `.xlsx`, `.xls`, or `.csv` file via
   `POST /api/quizzes/import` (multipart: `file`, `title`, `description`).
   Download a ready-to-fill template from the same page (`GET
   /api/quizzes/template`) — expected columns are:

   | Question | Option A | Option B | Option C | Option D | Correct Option (A-D) | Points | Time Limit (s) |
   |---|---|---|---|---|---|---|---|

   `Correct Option` accepts `A`-`D` or `1`-`4`. `Points` and `Time Limit (s)`
   are optional and default to 100 / 20 seconds if left blank. Parsing lives
   in `QuizImportService` — CSV parsing is a small hand-rolled quoted-field
   splitter (no extra dependency); Excel parsing uses Apache POI.

Either path lands you back on `host.html` with the new quiz preselected,
ready to create a room from it.

## Player identity vs. display name

Nicknames are **not** a unique identity — two different people can pick the
same name in the same room (e.g. two "Alex"s). Every `Player` row has its own
database ID, and that `playerId` is what scoring, answer submission, and
duplicate-answer prevention are keyed on internally. Wherever a nickname is
shown in the UI (player lists, leaderboards, final results), it's paired with
a small `#<playerId>` tag so two same-named players stay visually
distinguishable. Registered users (anyone who's gone through `index.html`)
resume their existing `Player` row if they rejoin the same room — matched by
`(room, userId)`, never by nickname — so refreshing the page doesn't fork
their score into a second identity; anonymous joins simply get a fresh row
each time.

## Why there's a short pause before question 1

Starting a quiz sends the host and every waiting player from `host.html` /
`waiting.html` to `play.html`, which opens a brand-new WebSocket connection —
unlike the transition between question 2, 3, etc., where everyone is already
connected and just waiting. If the first question broadcast fired
immediately, it would race that page navigation and go out to a room nobody
has subscribed to yet (STOMP doesn't replay missed messages), so the first
question would silently never appear. `GameEngineService` now waits
`QUIZ_START_DELAY_MS` (4 seconds) after broadcasting `QUIZ_STARTED` before
pushing question 1, giving every client time to land on `play.html` and
resubscribe. `play.html` shows a "Get ready!" placeholder during that gap.

## A note on the demo seed data

The pre-seeded demo quiz (`data.sql`) inserts rows with fixed IDs (1-5) so
they're stable and predictable. On H2, explicitly inserting IDs into an
IDENTITY column doesn't advance the database's internal auto-increment
sequence — so without a fix, the *first* quiz you create through the app
(where Hibernate lets the DB assign the ID) would collide with a seeded ID
and fail with a primary-key violation. `IdentitySequenceSyncRunner` fixes
this on every startup by nudging each affected table's sequence past its
current max ID — it's transparent and you shouldn't need to think about it,
but it explains why that class exists if you're reading the code.

## Architecture

```
┌─────────────┐   REST (join/create/start)   ┌──────────────────────┐
│  Browser /   │ ───────────────────────────▶ │   RoomController      │
│  Mobile app  │                               │   QuizController      │
│              │ ◀────────── WebSocket ──────▶ │   QuizWebSocketCtrl   │
└─────────────┘   STOMP over SockJS (/ws)      └───────────┬───────────┘
                                                            │
                                                  ┌─────────▼──────────┐
                                                  │  GameEngineService  │  <- core real-time logic
                                                  │  (per-room runtime, │
                                                  │   timers, scoring)  │
                                                  └─────────┬──────────┘
                                                            │
                                        ┌───────────────────┼───────────────────┐
                                        ▼                   ▼                   ▼
                                 RoomRepository     PlayerRepository   PlayerAnswerRepository
                                        │                   │                   │
                                        └───────────── JPA / H2-Postgres ───────┘
```

**Key design decisions**

- **Persistent vs. ephemeral state.** Rooms, players, and final scores live in the
  database (durable, queryable, survives restarts for reporting). The *hot* game
  state — which question is currently open, who has already answered it, the
  countdown timer — lives in memory (`GameEngineService.RoomRuntime`), so the
  answer-submission path never blocks on a lock across the whole system, only
  per-room.
- **STOMP topics per room** (`/topic/room/{code}/question`, `.../leaderboard`,
  `.../question-closed`, `.../state`) so broadcasts are cheap and clients only
  receive events for the room they're in.
- **Server-authoritative timing and scoring.** The client shows a countdown for
  UX, but the server independently times each answer from the moment it
  broadcast the question, and rejects answers submitted after it has closed the
  question — this prevents clients from cheating on either the timer or the score.
- **Speed-bonus scoring**: correct answers earn the question's base points plus a
  bonus that decays linearly with response time, rewarding both accuracy and speed
  (classic Kahoot-style scoring), configurable in `application.yml`.
- **Idempotent answer submission**: each player can answer a given question
  exactly once, enforced with a concurrent set in the room runtime (safe under
  simultaneous submissions from many players).

## Tech stack

- Java 17, Spring Boot 3.2
- Spring Web (REST), Spring WebSocket + STOMP (real-time), Spring Data JPA
- **H2, file-based, by default** — persists to `./data/quizdb.mv.db` on disk, so
  users, rooms, and quiz results survive restarts with zero setup. Postgres
  dependency is included and ready to swap in for production (see
  `application.yml`, and the "Switching to Postgres" section below).
- Lombok for boilerplate reduction
- Plain multi-page JS client (`src/main/resources/static/*.html`) using
  SockJS/STOMP.js, so you can demo the whole flow without a separate frontend
  build step

## User accounts & persisted results

Alongside `Room`/`Player` (per-quiz-session state), there's now a `User` entity:

- `POST /api/users` — get-or-create a user by username (no password — the
  product goal is frictionless join-by-code, not secure auth). Returns `{id, username}`.
- Joining a room accepts an optional `userId`; if given, that play session's
  `Player` row is linked to the `User`, so it shows up in their history.
- `GET /api/users/{id}/results` — a user's full quiz history (quiz title, room
  code, score, rank, total players, room status, timestamp), computed by
  joining `Player` → `Room` → `Quiz` and comparing against that room's final
  standings. This is real relational data pulled from the database each call,
  not cached — see `UserService.getResultHistory`.

If you need real authentication later, swap the password-less `getOrCreate`
flow for Spring Security + JWT/OAuth without touching the `Player`/`Room`
schema — `User` already sits at the right layer for it.

## Running it

```bash
mvn spring-boot:run
```

Then open **http://localhost:8080** in two or more browser tabs/windows (or
different devices on the same network) and walk through the pages:

1. **index.html** (home) — enter a name; this calls `POST /api/users` and
   creates/reuses your `User` row.
2. **host.html** — one person picks the pre-seeded demo quiz and clicks
   **Create Room**, gets a room code, and watches players join live.
3. **join.html → waiting.html** — everyone else enters that code and their
   name, and waits in the lobby until the host starts.
4. **host.html → play.html** — host clicks **Start Quiz**; every connected
   page jumps to **play.html** simultaneously. Players answer against a
   server-timed countdown; the host sees a read-only monitor view. The live
   leaderboard updates after every answer.
5. **results.html** — once the last question closes, everyone is redirected
   here to see final standings.
6. **history.html** — anyone can revisit this anytime to see their full
   persisted quiz history, pulled straight from the database.

H2 console (inspect data live) is available at `http://localhost:8080/h2-console`
— JDBC URL `jdbc:h2:file:./data/quizdb`, user `sa`, empty password.

### Switching to Postgres

Comment out the H2 `datasource` block in `application.yml` and uncomment the
Postgres block (already stubbed there), pointing at a real database — the
JPA entities, repositories, and services need zero changes since they're
written against Spring Data JPA, not H2-specific SQL. For production, also
change `ddl-auto` to `validate` and manage schema changes with Flyway or
Liquibase instead of letting Hibernate auto-update the schema.

## REST API

| Method | Path                     | Body                              | Description                        |
|--------|--------------------------|------------------------------------|-------------------------------------|
| POST   | `/api/auth/register`    | `{ username, password, role }`     | Create an account (HOST or PLAYER)  |
| POST   | `/api/auth/login`       | `{ username, password }`           | Log in, returns `{id, username, role}` |
| GET    | `/api/quizzes?userId=`  | —                                   | List quizzes visible to this user   |
| GET    | `/api/quizzes/{id}`      | —                                   | Get one quiz with its questions     |
| POST   | `/api/quizzes`           | `ManualQuizRequest` JSON            | Create a new quiz manually          |
| POST   | `/api/quizzes/import`    | multipart: `file`, `title`, `description?`, `publicQuiz?`, `ownerUserId?` | Bulk-create a quiz from Excel/CSV |
| GET    | `/api/quizzes/template`  | —                                   | Download the .xlsx import template  |
| POST   | `/api/rooms`             | `{ quizId, hostName, hostUserId? }` | Create a room (HOST role required if hostUserId given) |
| POST   | `/api/rooms/{code}/join` | `{ nickname, userId? }`             | Join a room, returns `playerId`     |
| POST   | `/api/rooms/{code}/start`| —                                   | Host starts the quiz                |
| GET    | `/api/rooms/{code}/players` | —                                | Current player roster (for the waiting room) |
| GET    | `/api/rooms/{code}/summary` | —                                | Room status + leaderboard, fetchable anytime |
| GET    | `/api/users/{id}/results`| —                                   | A user's persisted play history     |
| GET    | `/api/users/{id}/hosted-rooms` | —                              | Rooms this user has hosted          |

## WebSocket (STOMP) API

Connect to `ws(s)://<host>/ws` (SockJS-wrapped).

**Subscribe:**
- `/topic/room/{code}/question` — new question payload
- `/topic/room/{code}/question-closed` — correct answer + response count
- `/topic/room/{code}/leaderboard` — live-ranked leaderboard, sent after every answer
- `/topic/room/{code}/state` — lifecycle events (`PLAYER_JOINED`, `QUIZ_STARTED`, `QUIZ_FINISHED`)
- `/user/queue/answer-result` — private ack of your own answer's correctness/points
- `/user/queue/errors` — private rejection notices (e.g., late or duplicate answer)

**Send:**
- `/app/room/{code}/answer` — `{ playerId, questionId, selectedOption, clientElapsedMs }`

## Extending toward production

- **Auth hardening**: current auth is intentionally minimal (BCrypt password
  check, no session/token) — add Spring Security + JWT or OAuth if this ever
  needs to run outside a trusted classroom setting.
- **Horizontal scaling**: the in-memory `RoomRuntime` map assumes one instance.
  For multiple instances, move that state to Redis and switch the STOMP broker
  from the simple in-memory broker to a relay (RabbitMQ or Redis pub/sub) via
  `enableStompBrokerRelay(...)` in `WebSocketConfig`.
- **Reconnect handling**: track `sessionId` on `Player` (field already present)
  to let a dropped player rejoin mid-quiz and resync current question/leaderboard.
- **Frontend**: replace the static test client with a React/Vue SPA using the
  same REST + STOMP contracts — nothing on the backend needs to change.
- **Question types**: extend `Question`/`QuestionBroadcastDTO` for multi-select,
  true/false, or free-text with fuzzy matching.
- **Persistence**: switch the datasource block in `application.yml` to Postgres
  and set `ddl-auto: validate` with Flyway/Liquibase migrations for production.

## Project layout

```
src/main/java/com/quiz/
├── QuizApplication.java
├── config/          WebSocket, CORS, scheduler beans
├── model/           JPA entities (Quiz, Question, Room, Player, PlayerAnswer)
├── repository/      Spring Data JPA repositories
├── dto/             Request/response/broadcast payloads
├── service/         QuizService, ScoringService, RoomCodeGenerator,
│                    GameEngineService (core real-time engine)
├── controller/      RoomController, QuizController (REST),
│                    QuizWebSocketController (STOMP)
└── exception/       Custom exceptions + @RestControllerAdvice handler
src/main/resources/
├── application.yml
├── data.sql          demo quiz seed data (idempotent MERGE, safe on restart)
└── static/           multi-page browser client
    ├── index.html     home — enter name, choose host/join
    ├── host.html      pick/create a quiz, create room, watch players join, start
    ├── create-quiz.html  build a quiz manually or import from Excel/CSV
    ├── join.html      enter room code + name
    ├── waiting.html   player lobby before host starts
    ├── play.html      live question/timer/answer + leaderboard
    ├── results.html   final leaderboard
    ├── history.html   a user's persisted quiz history
    └── assets/
        ├── common.css  shared cream/pink theme
        └── common.js   session state, REST helper, STOMP connection helper
```
