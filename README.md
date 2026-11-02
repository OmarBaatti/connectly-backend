# Connectly

Connectly is a location-aware community backend. People meet in a global chat, in one chat for every
country and region, and in interest chats (readers, IT, fitness, ...), and they can message each other
privately. Every user decides how much of their location others can see: a point shifted by 5-10 km,
only their region, or nothing at all. Moderators and admins keep the community safe.

Final project for the Backend Programming course (Spring and PostgreSQL). It offers a REST API and a GraphQL API
over the same services.

## Contents

- [Quick start](#quick-start) · [Configuration](#configuration) · [Trying the API](#trying-the-api)
- [Features](#features) · [Roles](#roles-and-permissions) · [Data model](#data-model) · [API reference](#api-reference)
- [GraphQL](#graphql) · [Location privacy](#location-privacy) · [Author badges](#author-badges) · [Security](#security)
- [Third-party APIs](#third-party-apis-and-data) · [Project structure](#project-structure) · [Tests](#tests) · [Credits](#credits)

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
bundled in case that service is down), about 3,860 regions (bundled GeoNames data), the 12 interest categories, every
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
| `JWT_EXPIRATION_MINUTES` | `60` | Token lifetime |
| `STORAGE_PROVIDER` | `local` | `local` saves profile images to `uploads/`; `cloudinary` uses Cloudinary |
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
   It contains every feature (92 requests with example payloads and tests) and is meant to be played from top to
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
- Rate limiting, login lockout, CORS, security headers (see [Security](#security)).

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

## Data model

19 tables. Two inheritance hierarchies use JPA's `JOINED` strategy: a base table holds the shared columns and each
subtype has its own table.

```
users ──1:1── user_locations ──n:1── countries ──1:n── regions
  │                                        │                │
  │                           country_chat_rooms     region_chat_rooms        ┐
  │                                        │                │                 │ subtypes of
  │                                        └─── chat_rooms ──┘                 │ chat_rooms
  │                          global_chat_rooms · interest_chat_rooms ──n:1── categories
  │
  ├── messages ── room_messages (in a chat room)   ┐ subtypes of messages
  │            └─ direct_messages (in a conversation) ┘
  ├── conversations (a pair of users)
  ├── reactions · message_reports · mutes · bans · friendships
```

Every country and every region has exactly one chat room; every interest category has one global chat room.

## API reference

The complete, always up-to-date reference is Swagger UI. Summary (all paths need a token except the public ones):

| Area | Endpoints |
|---|---|
| Auth (public) | `POST /api/auth/register`, `POST /api/auth/login`; `GET /api/auth/me` |
| Profile | `GET`/`PATCH /api/users/me`, `PUT /api/users/me/password`, `POST`/`DELETE /api/users/me/profile-image`, `GET /api/users/{id}` |
| Location | `GET`/`PUT`/`DELETE /api/users/me/location`, `GET /api/users/nearby` |
| Rooms | `GET /api/rooms` (filters `type`, `q`, `countryCode`, `sort`), `GET /api/rooms/{id}`, `GET /api/categories` |
| Messages | `GET`/`POST /api/rooms/{id}/messages`, `PATCH`/`DELETE /api/rooms/{id}/messages/{messageId}` |
| Reactions | `GET /api/reactions`; `PUT`/`DELETE` on `.../messages/{messageId}/reactions` (rooms and conversations) |
| Reports | `POST` on `.../messages/{messageId}/reports` (rooms and conversations), `GET /api/reports/mine` |
| Friends | `POST`/`GET /api/friends/requests`, `POST .../{id}/accept`, `DELETE .../{id}`, `GET /api/friends`, `DELETE /api/friends/{userId}` |
| Private messages | `POST`/`GET /api/conversations`, `GET`/`POST .../{id}/messages`, `PATCH`/`DELETE .../{id}/messages/{messageId}` |
| Statistics | `GET /api/stats/rooms/top`, `/rooms/{id}/activity`, `/users/top`, `/countries`, `/me` |
| Moderation (moderator, admin) | `/api/moderation/users`, `.../users/{id}/mutes`, `.../users/{id}/ban`, `/mutes`, `/bans`, `/reports` (+ `resolve`, `dismiss`), `/stats` |
| Admin | `PATCH /api/admin/users/{id}/role`, `POST`/`PUT`/`DELETE /api/admin/categories`, `GET /api/admin/stats` |
| Files (public) | `GET /files/profile/{name}` |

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

- **Passwords** are hashed with BCrypt; registration limits them to 8-72 characters with a letter and a digit.
- **JWT** (HS512) with an expiry; a ban or demotion applies at once because the user is reloaded on every request.
- **Authorization** by URL (`/api/moderation/**`, `/api/admin/**`) and again inside the services (rank rules, ownership checks). Private conversations answer "not found" to outsiders, moderators included.
- **Input validation** on every body and parameter, one error format, no stack traces or SQL in responses.
- **Rate limiting:** login and registration per address, chat, reactions, reports, uploads and location per user; over the limit you get `429` with a `Retry-After` header. Five wrong passwords for one email lock that account's logins for up to 15 minutes. Counters are kept in memory, so several servers would need a shared store.
- **CORS** only for the origins in `CORS_ALLOWED_ORIGINS`, without credentials (the token travels in the `Authorization` header).
- **Security headers** on every response: `Content-Security-Policy: default-src 'none'`, `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`, `Permissions-Policy`, `Cache-Control: no-store`, and HSTS over HTTPS. Swagger UI and GraphiQL are exempt from the strict content policy only.
- **Uploads** are checked by their real bytes (JPEG, PNG, GIF, WebP), limited to 5 MB and stored under server-generated names; SVG is refused.
- **Secrets** live in `.env` (never committed) or real environment variables; `.env.example` has placeholders only. The Docker image runs as a normal user, not as root.

## Third-party APIs and data

| Service | Used for | Key needed |
|---|---|---|
| [apicountries.com](https://www.apicountries.com) | Countries with nationality ("Italian"), flag and coordinates, seeded at startup (a copy is bundled as a fallback) | no |
| [OpenStreetMap Nominatim](https://nominatim.org) | Reverse geocoding: a position becomes a country and a region | no |
| [Cloudinary](https://cloudinary.com) | Optional storage for profile images | only if `STORAGE_PROVIDER=cloudinary` |
| [GeoNames](https://www.geonames.org) | Bundled list of the first-level divisions of every country (the regions) | no (data file) |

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

170 tests: unit tests for the pure logic (badge rules, geo maths, rate limiter, image validation), and integration tests
that run the whole stack against PostgreSQL and roll back afterwards, so they need the database from `.env` to be
reachable. The Postman collection has 124 assertions of its own and can be run with Newman (see above).

## Credits

Reverse geocoding by [OpenStreetMap Nominatim](https://nominatim.org) (data © OpenStreetMap contributors, ODbL).
Region names come from [GeoNames](https://www.geonames.org), licensed under CC BY 4.0.
