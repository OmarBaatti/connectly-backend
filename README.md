# Connectly

Connectly is a location-aware community backend. People meet in a global chat, in one chat for every
country and region, and in interest chats (readers, IT, fitness, ...), and they can message each other
privately. Every user decides how much of their location others can see: a point shifted by 5-10 km,
only their region, or nothing at all. Moderators and admins keep the community safe.

Final project for the Backend Programming course (Spring and PostgreSQL). It offers a REST API and a GraphQL API
over the same services.

## Contents

- [Quick start](#quick-start) · [Configuration](#configuration) · [Trying the API](#trying-the-api)
- [Features](#features) · [Roles](#roles-and-permissions) · [Architecture](#architecture) · [Data model](#data-model) · [API reference](#api-reference)
- [GraphQL](#graphql) · [Location privacy](#location-privacy) · [Author badges](#author-badges) · [Security](#security)
- [Third-party APIs](#third-party-apis-and-data) · [Project structure](#project-structure) · [Tests](#tests) · [Limitations](#known-limitations-and-future-work) · [Credits](#credits)

Design decisions and their reasons are in [docs/DESIGN.md](docs/DESIGN.md).

## Quick start

### With Docker (nothing else to install)

```bash
cp .env.example .env
docker compose up --build
```

The placeholders in `.env.example` work as they are, so no editing is needed to try the project. Change the secrets
before putting it anywhere real. The first start takes a few minutes (it builds the app and creates the database);
when the log shows `Started ConnectlyApplication`, open <http://localhost:8080/swagger-ui.html>.

Stop with `Ctrl+C`; `docker compose down -v` also deletes the data.

### Without Docker

You need JDK 21 and a running PostgreSQL (15 or newer).

```bash
psql -U postgres -c "CREATE DATABASE connectly;"
cp .env.example .env        # then put your real DB_PASSWORD in it
./mvnw spring-boot:run      # on Windows PowerShell: .\mvnw.cmd spring-boot:run
```

Check it is up: <http://localhost:8080/actuator/health>.

### What happens on the first start

The app creates its tables, then seeds the global chat room, the 250 countries (from apicountries.com, with a copy
bundled in case that service is down), about 4,100 regions (bundled GeoNames data plus the regions the map draws), the 12 interest categories, every
chat room that goes with them, and, if `ADMIN_EMAIL` and `ADMIN_PASSWORD` are set, the first admin account.
Starting again changes nothing.

## Configuration

Settings come from the `.env` file (never committed) or from real environment variables. Only the first three are
mandatory.

| Variable | Default | Description |
|---|---|---|
| `DB_PASSWORD` | - | Database password (required) |
| `JWT_SECRET` | - | Token signing key, at least 32 characters (required; the app refuses to start otherwise) |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | - | If both are set, an `ADMIN` account is created at startup (password: 8+ characters) |
| `ADMIN_USERNAME` | `admin` | Username of that account |
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME` | `localhost`, `5432`, `connectly`, `postgres` | Database connection |
| `JWT_EXPIRATION_MINUTES` | `15` | Lifetime of the access token |
| `JWT_REFRESH_DAYS` | `30` | Lifetime of the refresh token (the login session) |
| `REFRESH_COOKIE_SECURE` | `false` | Set to `true` when the site is served over HTTPS, so the refresh cookie is never sent over plain HTTP |
| `STORAGE_PROVIDER` | `local` | `local` saves profile pictures and subject icons to `uploads/`; `cloudinary` uses Cloudinary |
| `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET` | - | Only for `cloudinary` |
| `PUBLIC_BASE_URL` | `http://localhost:8080` | Address clients use to reach the server; builds image URLs |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000,http://localhost:5173` | Browser origins allowed to call the API |
| `RATE_LIMIT_ENABLED` | `true` | Rate limiting on or off (off only for tests) |
| `TRUST_FORWARD_HEADERS` | `false` | Trust `X-Forwarded-For`; only behind a reverse proxy you control |
| `SWAGGER_ENABLED` | `true` | `false` hides Swagger UI, GraphiQL and schema introspection (use it in production) |

Profile images work out of the box with `local` storage, so nobody needs an external account.

## Trying the API

1. **Swagger UI**, <http://localhost:8080/swagger-ui.html>: log in with `POST /api/auth/login`, press *Authorize* and
   paste the token.
2. **Postman**: import [postman/Connectly.postman_collection.json](postman/Connectly.postman_collection.json).
   It contains every feature (134 requests with example payloads and tests) and is meant to be played from top to
   bottom with *Run collection*. It uses three people: the main user, a second user, and the admin. Each request already
   carries the right token. The defaults of `adminEmail` and `adminPassword` match `.env.example`; if you changed
   `ADMIN_EMAIL`/`ADMIN_PASSWORD`, change those two collection variables too. Names are generated per run, so it can be
   run again. Registration is limited to 10 per hour per address, so after many runs wait or start the app with
   `RATE_LIMIT_ENABLED=false`.
3. **From the command line**: `npx newman run postman/Connectly.postman_collection.json --working-dir postman`
   (add `--env-var adminEmail=... --env-var adminPassword=...` if you changed the admin).
4. **GraphiQL**, <http://localhost:8080/graphiql>, for GraphQL (add `{"Authorization": "Bearer <token>"}` in its
   Headers tab).

## Features

**Accounts**
- Registration and login (BCrypt, JWT), profile editing, password change, profile image upload.
- Three roles: `USER`, `MODERATOR`, `ADMIN`.

**Location privacy**
- Three modes: a shifted point, region only, or anonymous; "people nearby" search; erase your position at any time.

**Chat**
- One global room, one room per country and per region, and interest rooms, searchable by type, name and country and sortable by activity.
- Messages in any room by any user, with cursor pagination, editing and deleting.
- Author badges (`Local`, `Connational`, `Italian`, `Foreigner`, ...) computed per room.
- Reactions (ten emoji), friends, private conversations with an inbox.

**Safety**
- Reports on room and private messages; moderators work a report queue, mute for a set time, ban, and delete messages;
  admins change roles and manage interest categories.
- Rate limiting, login lockout, input hygiene, audit log, CORS, security headers (see [Security](#security)).

**Insight**
- Statistics: most active rooms and users, daily activity per room, community per country, personal statistics, a
  moderation dashboard and a platform overview.

**Two APIs**
- REST (documented in Swagger) and GraphQL over the same services.

## Roles and permissions

| Role | Can |
|---|---|
| `USER` | chat, private messages, reactions, friends, reports, their own profile |
| `MODERATOR` | everything a user can, plus delete any message, work the report queue, mute, ban and unban users |
| `ADMIN` | everything a moderator can, plus change roles and manage interest categories |

You can only mute or ban someone who ranks below you: moderators handle users, admins handle users and moderators, and
nobody sanctions an admin or themselves. Roles and bans are read from the database on every request, so a change applies
at once.

## Architecture

```mermaid
flowchart LR
    C[Browser or Postman] --> G[Request guard<br/>URL and size checks]
    G --> S[Spring Security<br/>CORS, JWT, rate limits]
    S --> R[REST controllers]
    S --> Q[GraphQL resolvers]
    R --> V[Services<br/>rules and transactions]
    Q --> V
    V --> D[Repositories<br/>JPA and SQL]
    D --> P[(PostgreSQL)]
    V --> X[Nominatim, apicountries.com,<br/>Cloudinary]
```

Controllers and resolvers only translate HTTP/GraphQL; every rule lives in a service, so REST and GraphQL behave identically.

## Data model

20 tables. Two inheritance hierarchies use JPA's `JOINED` strategy: a base table holds the shared columns and each
subtype has its own table (`chat_rooms` with four subtypes, `messages` with two).

```mermaid
erDiagram
    USERS ||--o| USER_LOCATIONS : has
    USER_LOCATIONS }o--o| COUNTRIES : "lives in"
    USER_LOCATIONS }o--o| REGIONS : "lives in"
    COUNTRIES ||--o{ REGIONS : contains
    CHAT_ROOMS ||--o| GLOBAL_CHAT_ROOMS : "is a"
    CHAT_ROOMS ||--o| COUNTRY_CHAT_ROOMS : "is a"
    CHAT_ROOMS ||--o| REGION_CHAT_ROOMS : "is a"
    CHAT_ROOMS ||--o| INTEREST_CHAT_ROOMS : "is a"
    COUNTRY_CHAT_ROOMS ||--|| COUNTRIES : "one room per"
    REGION_CHAT_ROOMS ||--|| REGIONS : "one room per"
    INTEREST_CHAT_ROOMS }o--|| CATEGORIES : about
    MESSAGES ||--o| ROOM_MESSAGES : "is a"
    MESSAGES ||--o| DIRECT_MESSAGES : "is a"
    ROOM_MESSAGES }o--|| CHAT_ROOMS : "written in"
    DIRECT_MESSAGES }o--|| CONVERSATIONS : "written in"
    USERS ||--o{ MESSAGES : sends
    CONVERSATIONS }o--|| USERS : "between two"
    MESSAGES ||--o{ REACTIONS : receives
    MESSAGES ||--o{ MESSAGE_REPORTS : "is reported in"
    USERS ||--o{ REACTIONS : gives
    USERS ||--o{ MESSAGE_REPORTS : files
    USERS ||--o{ MUTES : "can be under"
    USERS ||--o{ BANS : "can be under"
    USERS ||--o{ REFRESH_TOKENS : "stays logged in with"
    USERS ||--o{ FRIENDSHIPS : "takes part in"
```

Every country and every region has exactly one chat room; every interest category has one global chat room.

## API reference

The complete, always up-to-date reference is Swagger UI. Summary (all paths need a token except the public ones):

| Area | Endpoints |
|---|---|
| Auth (public) | `POST /api/auth/register`, `POST /api/auth/login`, `POST /api/auth/refresh`, `POST /api/auth/logout`; `GET /api/auth/me` |
| Profile | `GET`/`PATCH /api/users/me`, `PUT /api/users/me/password`, `POST`/`DELETE /api/users/me/profile-image`, `GET /api/users/{id}` (with online status and your relationship to them), `GET`/`PUT /api/users/me/privacy` (appear in the list, show online status, accept messages from strangers) |
| People | `GET /api/people` (search, scopes ALL, NEARBY, ZONE, FRIENDS, ONLINE, and filters that combine: `countryCode`, `regionCode`, `maxDistanceKm`, `interests`, `friendsOnly`, `onlineOnly`) |
| Interests | `GET`/`PUT /api/users/me/interests` (up to 10 subjects; a profile lists them) |
| Location | `GET`/`PUT`/`DELETE /api/users/me/location`, `GET /api/users/nearby`, `GET /api/map/pins` (people in a map area, grouped by zoom) |
| Rooms | `GET /api/rooms` (filters `type`, `q`, `countryCode`, `sort`), `GET /api/rooms/{id}`, `GET /api/categories` |
| Map people | `GET /api/map/people` (everyone who shows an approximate position, ungrouped, cacheable 10 s) and `GET /api/map/pins` (the same, grouped by the server for an area and zoom) |
| Map zones | `GET /api/zones` (global room and every country with its room), `GET /api/zones/countries/{code}/regions` (regions that have a map polygon, with their rooms) |
| Messages | `GET`/`POST /api/rooms/{id}/messages` (a post may carry `replyToId`; every message then has `replyTo`, a short quote),  `PATCH`/`DELETE /api/rooms/{id}/messages/{messageId}` |
| Reactions | `GET /api/reactions`; `PUT`/`DELETE` on `.../messages/{messageId}/reactions` (rooms and conversations) |
| Reports | `POST` on `.../messages/{messageId}/reports` (rooms and conversations), `GET /api/reports/mine` |
| Friends | `POST`/`GET /api/friends/requests`, `POST .../{id}/accept`, `DELETE .../{id}`, `GET /api/friends`, `DELETE /api/friends/{userId}` |
| Private messages | `POST`/`GET /api/conversations` (each row has `unreadCount`), `POST .../{id}/read`, `GET`/`POST .../{id}/messages`, `PATCH`/`DELETE .../{id}/messages/{messageId}` |
| Live updates | WebSocket at `/ws` (not in Swagger or Postman): first message `{"type":"auth","token":"<jwt>"}`, then `{"type":"watch","roomId":n}` and `{"type":"ping"}`; the server answers `ready`/`pong` and pushes notices `room`, `conversation` and `notifications` (no content: the browser then asks the REST endpoints) |
| Account | `GET /api/users/me/export` (everything held about you, as a download), `DELETE /api/users/me` with `{"password"}` (deletes the account) |
| Notifications | `GET /api/notifications/summary`: unread messages and conversations, friend requests waiting, active mute |
| Statistics | `GET /api/stats/rooms/top`, `/rooms/{id}/activity`, `/users/top`, `/countries`, `/me` |
| Moderation (moderator, admin) | `/api/moderation/users`, `.../users/{id}/mutes`, `.../users/{id}/ban`, `/mutes`, `/bans`, `/reports` (+ `resolve`, `dismiss`), `/stats` |
| Admin | `PATCH /api/admin/users/{id}/role`, `POST`/`PUT`/`DELETE /api/admin/categories` (with an optional emoji), `POST`/`DELETE /api/admin/categories/{id}/image` (the subject's icon), `GET /api/admin/stats` |
| Files (public) | `GET /files/profile/{name}`, `GET /files/category/{name}` |

Lists are paginated (`page`/`size`, response with `totalElements` and `totalPages`); message feeds use a cursor
(`before` / `nextBefore`) because they grow while being read. Every error has the same JSON shape (`status`, `error`,
`message`, `path`, and `violations` for validation problems).

## GraphQL

A second way to use the same application: `POST /graphql` with the same `Authorization: Bearer <token>` header. The
schema is in [src/main/resources/graphql](src/main/resources/graphql).

```graphql
query {
  rooms(type: REGION, countryCode: "IT", size: 3) {
    content {
      __typename name
      ... on RegionRoom { country { name } messages(size: 2) { content { content author { username badge { label } } } } }
    }
  }
}
```

- **Queries:** `me` (with lazily loaded `stats`), `user`, `rooms`, `room`, `categories`, `topRooms`, `roomActivity`, `search` (a union of people and rooms).
- **Mutations:** `postMessage`, `postMessages` (batch of up to 10), `editMessage`, `deleteMessage`, `reactToMessage`, `removeReaction`, `updateProfile`.
- `Room` is an interface with four types mirroring the room hierarchy; a room, its messages, their authors, badges and reactions come back in one request.
- **Same rules as REST:** it calls the same services, so validation, ownership, mutes, bans and rate limits apply.
- **Errors** return HTTP 200 with an `errors` array; `extensions.classification` (`BAD_REQUEST`, `NOT_FOUND`, `FORBIDDEN`, ...) and `extensions.code` (`CONFLICT`, `TOO_MANY_REQUESTS`, ...) say what happened.
- **Limits:** queries nested deeper than 10 levels are refused and page sizes are capped.

## Location privacy

- The real position is stored but **never returned** by any endpoint.
- The shifted point others see is generated **once and stored**, 5-10 km from the real one, and always read back as
  stored, so refreshing cannot be used to triangulate the real position. Switching modes never creates a new sample.
- The position can change at most once every 24 hours; the shifted point is regenerated only if the user moves more than 10 km.
- `DELETE /api/users/me/location` erases everything stored about the position.
- Country and region come from OpenStreetMap Nominatim reverse geocoding and are matched to the seeded regions.

## Author badges

The tag next to a message author depends on the room and on where the author is. It is computed when messages are read,
so an author who later goes anonymous is hidden in old messages too.

| Room | Author | Badge |
|---|---|---|
| Global | anonymous | Anonymous |
| Global | anyone else | their nationality, e.g. Italian |
| Country | same country | Connational |
| Country | other country or anonymous | Foreigner |
| Region | same region | Local |
| Region | same country, other region | their nationality, e.g. Italian |
| Region | other country or anonymous | Foreigner |

## Security

**Who can do what**
- **Passwords** are hashed with BCrypt; registration limits them to 8-72 characters with a letter and a digit.
- **JWT** (HS512) access tokens that last 15 minutes; a ban or demotion applies at once because the user is reloaded on every request.
- **Sessions** use a refresh token that lasts 30 days. It is random, stored only as a SHA-256 hash, sent only in an `HttpOnly`, `SameSite=Strict` cookie restricted to `/api/auth`, and replaced by a new one every time it is used. Using an old token again later looks like a stolen copy and ends the whole session; logging out, changing the password or a ban ends it too. The cookie needs the frontend and the API on one origin (a reverse proxy, or the dev server's proxy), which also keeps CORS closed.
- **Authorization** by URL (`/api/moderation/**`, `/api/admin/**`) and again inside the services (rank rules, ownership checks). Private conversations answer "not found" to outsiders, moderators included.
- **Rate limiting:** login and registration per address, chat, reactions, reports, uploads and location per user; over the limit you get `429` with a `Retry-After` header. Five wrong passwords for one email lock that account's logins for up to 15 minutes. Counters are kept in memory, so several servers would need a shared store.

**Hostile input** (verified by sending 359 malformed and malicious requests: no 5xx, no leaked internals)
- **Validation** on every body and parameter, with one error format. Free text (messages, names, reasons) must be *plain text*: control characters such as NUL, invisible text-direction overrides and line separators are rejected with `400`. HTML is stored as typed and escaped where it is displayed.
- **Request guard**, before authentication: a broken URL escape (`%`, `%zz`, `%00`) is a `400`; JSON bodies over 1 MB are a `413` and bodies without a declared length a `411`. Uploads keep their own 5 MB limit and are checked by their real bytes (JPEG, PNG, GIF, WebP; SVG refused), stored under server-generated names.
- **GraphQL limits:** at most 10 levels deep and 300 fields per query, so neither a deeply nested nor a very wide query can be used to overload the server.

**What the client never sees** (exception shielding)
- Errors are always the same short JSON. No stack traces, SQL, constraint names, file paths or exception class names, including for errors produced by Tomcat itself (they are rewritten, so the server version is not disclosed either).

**Logs and secrets**
- An **audit log** (`AUDIT ...` lines) records logins, failed logins, lockouts, rate-limit hits, rejected requests, sanctions, role changes and report handling. Passwords, tokens and message texts are never logged, and values from clients are stripped of line breaks so they cannot forge log lines.
- Secrets live in `.env` (never committed) or real environment variables. The placeholders in `.env.example` let the project start, and the app warns at startup (naming the setting, never the value) when one is still in use.
- **CORS** only for the origins in `CORS_ALLOWED_ORIGINS`, without credentials. **Security headers** on every response: `Content-Security-Policy: default-src 'none'`, `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`, `Permissions-Policy`, `Cache-Control: no-store`, and HSTS over HTTPS (Swagger UI and GraphiQL are exempt from the strict content policy only). The Docker image runs as a normal user.

## Third-party APIs and data

| Service | Used for | Key needed |
|---|---|---|
| [apicountries.com](https://www.apicountries.com) | Countries with nationality ("Italian"), flag and coordinates, seeded at startup (a copy is bundled as a fallback) | no |
| [OpenStreetMap Nominatim](https://nominatim.org) | Reverse geocoding: a position becomes a country and a region | no |
| [Cloudinary](https://cloudinary.com) | Optional storage for profile pictures and subject icons | only if `STORAGE_PROVIDER=cloudinary` |
| [GeoNames](https://www.geonames.org) | Bundled list of the first-level divisions of every country (the regions) | no (data file) |
| [Natural Earth](https://www.naturalearthdata.com) | Region polygons for the map (used by the frontend); each region carries the code of its polygon | no (data file) |

The legacy REST Countries API was shut down and its replacement needs a key, which is why countries come from
apicountries.com.

## Project structure

```
src/main/java/com/connectly/
  auth/        registration, login, first admin          security/    JWT, filters, error handlers
  user/        profile, roles, admin endpoints           ratelimit/   rate limiter, login lockout
  location/    privacy modes, geocoding, nearby          storage/     image validation, local and Cloudinary
  geo/         countries and regions                     seed/        startup data
  chat/        rooms, messages, DMs, reactions, badges   stats/       statistics queries
  social/      friends                                   graphql/     GraphQL resolvers and wiring
  moderation/  sanctions, reports, moderator search      common/      error format, pagination, exceptions
  config/      security, CORS, OpenAPI
src/main/resources/graphql/    GraphQL schema      src/main/resources/seed/    countries and regions data
postman/                       Postman collection  docs/DESIGN.md              design decisions
```

## Tests

```bash
./mvnw test
```

331 tests: unit tests for the pure logic (badge rules, geo maths, rate limiter, image validation, text validation, exception shielding), and integration tests
that run the whole stack against PostgreSQL and roll back afterwards, so they need the database from `.env` to be
reachable. The Postman collection has 215 assertions of its own and can be run with Newman (see above).

## Known limitations and future work

- **Rate-limit counters are in memory:** one server only, reset on restart. Several servers would need a shared store such as Redis.
- **The schema is managed by Hibernate** (`ddl-auto=update`), as in the course. A real deployment should use migrations (Flyway).
- **Access tokens cannot be revoked** before they expire (15 minutes), except that bans and demotions are checked on every request. The refresh token behind them can be revoked.
- **Refresh cookie and CORS:** the cookie is same-origin only. A frontend on a different site would need credentialed CORS, which is deliberately not enabled.
- **No live updates:** chats are read by polling; WebSocket support and GraphQL subscriptions are not implemented.
- **Not implemented:** e-mail verification and password reset (they need a mail service), unread counters, blocking users, account deletion.
- **Cloudinary** storage is written against the official SDK but was only exercised through its interface, not against a real account; local storage is what is tested.
- **GraphQL N+1:** asking for the messages of many rooms in one query runs one database query per room; the size and depth limits bound it.
- **Tests need a reachable PostgreSQL** (the one in `.env`); Testcontainers would remove that requirement.

## Credits

Reverse geocoding by [OpenStreetMap Nominatim](https://nominatim.org) (data © OpenStreetMap contributors, ODbL).
Region names come from [GeoNames](https://www.geonames.org), licensed under CC BY 4.0. Region shapes on the map come from [Natural Earth](https://www.naturalearthdata.com), public domain.
