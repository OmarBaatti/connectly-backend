# Connectly

Connectly is a location-aware community backend. Users meet in a global chat, in one chat per
country and region, and in interest-based chats (readers, IT, fitness, ...), and can chat
privately. Each user decides how much of their location is visible: shifted by 5-10 km,
region only, or fully anonymous.

Final project for the Backend Programming course (Spring + PostgreSQL).

> Status: domain model, authentication, profiles, location privacy, rooms, messages, friends, private messages, reactions, reports, moderator and admin tools and statistics and security hardening and a GraphQL API are in place; final polish remains. Features are added phase by phase, see [docs/DESIGN.md](docs/DESIGN.md).

## Tech stack

- Java 21, Spring Boot 4.1 (Web MVC, Data JPA, Security, Validation, Actuator)
- PostgreSQL 18 (any 15+ works)
- JWT authentication with JJWT
- Maven (wrapper included, no local Maven needed)
- Third-party APIs: apicountries.com (countries), Nominatim (geocoding, regions), Cloudinary (optional image storage)

## Requirements

- JDK 21
- PostgreSQL running locally, or Docker (a `docker-compose.yml` is added in the next phase)

## Running locally

1. Create the database:
   ```bash
   psql -U postgres -c "CREATE DATABASE connectly;"
   ```
2. Create your environment file and fill in your values:
   ```bash
   cp .env.example .env
   ```
3. Start the app:
   ```bash
   ./mvnw spring-boot:run
   ```
   On Windows PowerShell use `.\mvnw.cmd spring-boot:run`.
4. Check it is up: <http://localhost:8080/actuator/health>
   API docs (Swagger UI): <http://localhost:8080/swagger-ui.html>

## Environment variables

| Variable | Required | Default | Description |
|---|---|---|---|
| `DB_HOST` | no | `localhost` | PostgreSQL host |
| `DB_PORT` | no | `5432` | PostgreSQL port |
| `DB_NAME` | no | `connectly` | Database name |
| `DB_USERNAME` | no | `postgres` | Database user |
| `DB_PASSWORD` | yes | - | Database password |
| `JWT_SECRET` | yes | - | Signing key, at least 32 characters |
| `JWT_EXPIRATION_MINUTES` | no | `60` | Token lifetime |
| `STORAGE_PROVIDER` | no | `local` | `local` (saves to `uploads/`) or `cloudinary` |
| `ADMIN_EMAIL` / `ADMIN_PASSWORD` | no | - | If both are set, an `ADMIN` account is created at startup (password at least 8 characters) |
| `ADMIN_USERNAME` | no | `admin` | Username of that account |
| `CORS_ALLOWED_ORIGINS` | no | `http://localhost:3000,http://localhost:5173` | Browser origins allowed to call the API |
| `RATE_LIMIT_ENABLED` | no | `true` | Switch rate limiting off (tests only) |
| `TRUST_FORWARD_HEADERS` | no | `false` | Trust `X-Forwarded-For`; only behind a proxy you control |
| `SWAGGER_ENABLED` | no | `true` | Set `false` in production to hide Swagger UI |
| `PUBLIC_BASE_URL` | no | `http://localhost:8080` | Address clients use to reach the server; builds image URLs |
| `CLOUDINARY_CLOUD_NAME` / `CLOUDINARY_API_KEY` / `CLOUDINARY_API_SECRET` | only for `cloudinary` | - | Cloudinary credentials |

Profile images work out of the box with `STORAGE_PROVIDER=local`, so nobody needs an external
account to run the project. Switch to `cloudinary` by filling in the three keys.

## Startup data

On first start the app creates the global chat room, the 250 countries (fetched from apicountries.com with a bundled fallback) and about 3,860 regions (bundled GeoNames data), each with its chat room, and the interest categories with their rooms. Running it again changes nothing.

## Profile images

By default images are saved in the `uploads/` folder and served at `/files/profile/...`, so no external account is needed. To use Cloudinary instead, set `STORAGE_PROVIDER=cloudinary` and the three `CLOUDINARY_*` variables. Only JPEG, PNG, GIF and WebP are accepted, checked from the file's bytes.

## Location privacy

- The real position is stored but never returned by any endpoint.
- The shifted point shown to others is generated once and stored, so refreshing cannot be used to triangulate the real position.
- A position can change at most once every 24 hours, and the shifted point is only regenerated if the user moves more than 10 km.
- `DELETE /api/users/me/location` erases everything stored about the position.
- Country and region come from OpenStreetMap Nominatim reverse geocoding.

## GraphQL

A second way to use the same application, at `POST /graphql` with the same `Authorization: Bearer <token>` header. The schema is in [src/main/resources/graphql](src/main/resources/graphql). In a browser, open <http://localhost:8080/graphiql> for a playground and the schema documentation (add the token in its Headers tab as `{"Authorization": "Bearer <token>"}`).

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

- **Queries:** `me` (with lazily loaded `stats`), `user`, `rooms`, `room`, `categories`, `topRooms`, `roomActivity`, `search`.
- **Mutations:** `postMessage`, `postMessages` (batch of up to 10), `editMessage`, `deleteMessage`, `reactToMessage`, `removeReaction`, `updateProfile`.
- **Same rules as REST:** it calls the same services, so validation, ownership, mutes, bans and rate limits apply. Chat mutations share their rate limits with REST.
- **Errors** come back with HTTP 200 and an `errors` array; `extensions.classification` (`BAD_REQUEST`, `NOT_FOUND`, `FORBIDDEN`, ...) and `extensions.code` (`CONFLICT`, `TOO_MANY_REQUESTS`, ...) say what happened.
- **Limits:** queries nested deeper than 10 levels are refused, page sizes are capped, and `SWAGGER_ENABLED=false` also switches off GraphiQL and schema introspection.

## Roles

| Role | Can |
|---|---|
| `USER` | chat, private messages, reactions, friends, reports, own profile |
| `MODERATOR` | everything a user can, plus delete any message, work the report queue, mute, ban and unban users |
| `ADMIN` | everything a moderator can, plus change roles and manage interest categories |

You can only mute or ban someone who ranks below you: moderators handle users, admins handle users and moderators, and nobody sanctions an admin or themselves.

## Security

- **Passwords** are hashed with BCrypt; registration limits them to 8-72 characters with a letter and a digit.
- **JWT** (HS512) with an expiry; the signing secret must be at least 32 characters or the app refuses to start. Roles and bans are checked against the database on every request, so a ban or demotion applies at once.
- **Authorization** by URL (`/api/moderation/**`, `/api/admin/**`) and again inside the services (rank rules, ownership checks). Private conversations answer "not found" to outsiders.
- **Input validation** on every request body and parameter, with one error format and no stack traces or SQL in responses.
- **Rate limiting** (per address for login and registration, per user for chat, reactions, reports, uploads and location): over the limit you get `429` with a `Retry-After` header. Five wrong passwords for the same email lock that account's logins for up to 15 minutes. Counters are kept in memory, so a multi-server deployment would need a shared store.
- **CORS** allows only the origins in `CORS_ALLOWED_ORIGINS`, with no credentials (the token travels in the `Authorization` header).
- **Security headers** on every response: `Content-Security-Policy` (`default-src 'none'`), `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`, `Permissions-Policy`, `Cache-Control: no-store` and HSTS over HTTPS. Swagger UI is exempt from the strict content policy only.
- **Uploads** are checked by their real bytes (JPEG, PNG, GIF, WebP), limited to 5 MB, stored under server-generated names; SVG is refused.
- **Secrets** live in `.env` (never committed) or real environment variables; `.env.example` has placeholders only.

## Badges

The tag next to a message author depends on the room and on where the author is. It is computed when messages are read, so an author who later goes anonymous is hidden in old messages too.

| Room | Author | Badge |
|---|---|---|
| Global | anonymous | Anonymous |
| Global | anyone else | their nationality, e.g. Italian |
| Country | same country | Connational |
| Country | other country or anonymous | Foreigner |
| Region | same region | Local |
| Region | same country, other region | their nationality, e.g. Italian |
| Region | other country or anonymous | Foreigner |

## Tests

```bash
./mvnw test
```

Tests need the configured PostgreSQL database to be reachable.

## Features

Done:
- Registration and login with BCrypt-hashed passwords and JWT (`Authorization: Bearer <token>`)
- Three roles (`USER`, `MODERATOR`, `ADMIN`); permissions are checked on every request against the database
- First admin account created from environment variables
- One JSON error format for every failure (validation, auth, not found, conflicts, unexpected errors)
- Profile editing, password change and profile image upload (checked by content, stored locally or on Cloudinary)
- Three location privacy modes: a shifted point (5-10 km, generated once and stored), region only, or anonymous
- "People nearby": users within a radius, nearest first, with pagination
- Chat rooms: one global room, one per country and region, and interest rooms; searchable by type, name and country, sortable by activity
- Messages in any room by any user, with cursor pagination, edit and delete (own messages; moderators and admins can delete any)
- Friends: requests, accept or decline, unfriend; a request to someone who already asked you makes you friends at once
- Private conversations between any two users, with an inbox (most recent first, last message preview) and cursor-paginated messages
- Reactions (a fixed set of ten emoji) on room and private messages, with per-emoji counts
- Users can report a room message or a private message they received
- Moderator tools: find users (with sanctions and open-report counts), mute for a set time, ban and unban, and a report queue to resolve (optionally deleting the message) or dismiss
- GraphQL API (`POST /graphql`) over the same services: rooms as an interface with four types, a search union, nested room/message/badge queries in one request, mutations and a batch mutation
- Statistics: most active rooms and users, per-room daily activity, community by country, personal stats, a moderation dashboard and a platform overview
- Admin tools: change roles, create, rename and delete interest categories (each with its chat room)
- Author badges computed per room: `Local`, `Connational`, a nationality such as `Italian`, `Foreigner` or `Anonymous`

Planned: see [docs/DESIGN.md](docs/DESIGN.md) for the full list and roadmap.

## API

| Method | Path | Access | Description |
|---|---|---|---|
| POST | `/api/auth/register` | public | Create a user account, returns a JWT |
| POST | `/api/auth/login` | public | Returns a JWT |
| GET | `/api/auth/me` | authenticated | The current user |
| GET | `/api/users/me` | authenticated | Own profile |
| PATCH | `/api/users/me` | authenticated | Update username, first name, last name |
| PUT | `/api/users/me/password` | authenticated | Change password (needs the current one) |
| POST | `/api/users/me/profile-image` | authenticated | Upload an image (multipart `file`, max 5 MB) |
| DELETE | `/api/users/me/profile-image` | authenticated | Remove the image |
| GET | `/api/users/{id}` | authenticated | Public profile, trimmed to the owner's privacy mode |
| GET | `/api/users/me/location` | authenticated | Own location settings |
| PUT | `/api/users/me/location` | authenticated | Set mode and, optionally, position |
| DELETE | `/api/users/me/location` | authenticated | Erase the stored position |
| GET | `/api/users/nearby` | authenticated | People nearby (`radiusKm`, `page`, `size`) |
| GET | `/files/profile/{name}` | public | Locally stored profile images |
| GET | `/api/rooms` | authenticated | Search rooms: `type`, `q`, `countryCode`, `sort`, `page`, `size` |
| GET | `/api/rooms/{id}` | authenticated | One room |
| GET | `/api/rooms/{id}/messages` | authenticated | Messages, newest first (`before`, `size`) |
| POST | `/api/rooms/{id}/messages` | authenticated | Post a message (403 if muted) |
| PATCH | `/api/rooms/{id}/messages/{messageId}` | author | Edit a message |
| DELETE | `/api/rooms/{id}/messages/{messageId}` | author, moderator, admin | Delete a message |
| GET | `/api/reactions` | authenticated | The allowed emoji |
| PUT | `/api/rooms/{id}/messages/{messageId}/reactions` | authenticated | React (`{"emoji": "..."}`), idempotent |
| DELETE | `/api/rooms/{id}/messages/{messageId}/reactions?emoji=` | authenticated | Remove your reaction |
| POST | `/api/rooms/{id}/messages/{messageId}/reports` | authenticated | Report a message |
| GET | `/api/reports/mine` | authenticated | Your reports |
| GET | `/api/categories` | authenticated | Interest categories with their room id |
| GET | `/api/stats/rooms/top` | authenticated | Most active rooms (`days`, `type`, `limit`) |
| GET | `/api/stats/rooms/{id}/activity` | authenticated | Messages and authors per day (`days`) |
| GET | `/api/stats/users/top` | authenticated | Top posters (`days`, `limit`) |
| GET | `/api/stats/countries` | authenticated | Users and messages per country |
| GET | `/api/stats/me` | authenticated | Your own statistics |
| GET | `/api/moderation/stats` | moderator, admin | Report backlog, sanctions, moderator workload |
| GET | `/api/admin/stats` | admin | Platform totals and 30-day growth |
| GET | `/api/moderation/users` | moderator, admin | Find users: `q`, `role`, `banned`, `reported`, `sort` |
| POST, DELETE | `/api/moderation/users/{id}/mutes` | moderator, admin | Mute for `durationMinutes` / lift |
| GET | `/api/moderation/mutes` | moderator, admin | Mutes (`activeOnly`) |
| POST, DELETE | `/api/moderation/users/{id}/ban` | moderator, admin | Ban / unban |
| GET | `/api/moderation/bans` | moderator, admin | Bans (`activeOnly`) |
| GET | `/api/moderation/reports` | moderator, admin | Report queue by `status` |
| GET | `/api/moderation/reports/{id}` | moderator, admin | One report with the reported message |
| POST | `/api/moderation/reports/{id}/resolve` | moderator, admin | Close as handled (`deleteMessage` optional) |
| POST | `/api/moderation/reports/{id}/dismiss` | moderator, admin | Close with no action |
| PATCH | `/api/admin/users/{id}/role` | admin | Change a user's role |
| POST, PUT, DELETE | `/api/admin/categories[/{id}]` | admin | Create, rename, delete a category |
| POST | `/api/friends/requests` | authenticated | Send a friend request |
| GET | `/api/friends/requests` | authenticated | Pending requests (`direction=INCOMING\|OUTGOING`) |
| POST | `/api/friends/requests/{id}/accept` | recipient | Accept |
| DELETE | `/api/friends/requests/{id}` | sender or recipient | Cancel or decline |
| GET | `/api/friends` | authenticated | Your friends |
| DELETE | `/api/friends/{userId}` | authenticated | Remove a friend |
| POST | `/api/conversations` | authenticated | Open (or get) the private conversation with a user |
| GET | `/api/conversations` | authenticated | Your inbox |
| GET, POST | `/api/conversations/{id}/messages` | participants | Read / send private messages |
| PATCH, DELETE | `/api/conversations/{id}/messages/{messageId}` | author | Edit / delete a private message |
| PUT, DELETE | `/api/conversations/{id}/messages/{messageId}/reactions` | participants | React to a private message |
| POST | `/api/conversations/{id}/messages/{messageId}/reports` | participants | Report a private message |

Import [postman/Connectly.postman_collection.json](postman/Connectly.postman_collection.json) into Postman: "Login" stores the token for the other requests.

## Credits

Reverse geocoding by [OpenStreetMap Nominatim](https://nominatim.org) (data (c) OpenStreetMap contributors, ODbL). Region names come from [GeoNames](https://www.geonames.org), licensed under CC BY 4.0.
