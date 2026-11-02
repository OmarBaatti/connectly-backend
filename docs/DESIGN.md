# Connectly design notes

Working document: decisions taken, assumptions to confirm, and the roadmap.

## Exam requirements checklist

| Requirement | Plan | Status |
|---|---|---|
| Spring + PostgreSQL | Spring Boot 4.1, PostgreSQL | skeleton done |
| 8+ tables with meaningful relations | see Domain model | todo |
| At least one inheritance hierarchy | `ChatRoom` and `Message` hierarchies | todo |
| User management with updatable profile image | users + image upload | todo |
| Consistent REST APIs | DTO records, `ApiError` envelope, pagination | todo |
| JWT auth, 3+ roles | `USER`, `MODERATOR`, `ADMIN` | todo |
| Queries: filter, sort, aggregate, combined | see Queries | todo |
| Validation and error handling | Bean Validation + `@RestControllerAdvice` | todo |
| 2+ third-party APIs used in real logic | REST Countries, Nominatim, Cloudinary | todo |
| GitHub repo + README | README written, repo created | partly |
| Postman collection covering everything | built alongside each phase | todo |
| Extras | WebSocket chat, GraphQL, rate limiting, statistics | later |

## Domain model (draft)

- `User`: email, password hash, name, surname, username, registration date, profile image URL, role, location settings
- `UserLocation` (or embedded): real position (never exposed), **stored public position**, location mode, region, country
- `Country`, `Region`: seeded from REST Countries; each has exactly one chat room (1:1)
- `ChatRoom` (JOINED inheritance): `GlobalChatRoom`, `CountryChatRoom`, `RegionChatRoom`, `InterestChatRoom`
- `Category`: interest categories (readers, IT, fitness, ...), used by `InterestChatRoom`
- `Message` (JOINED inheritance): `RoomMessage` (in a room), `DirectMessage` (in a conversation)
- `Conversation`: a private chat between two users
- `Reaction`, `MessageReport`
- `Mute` (by a moderator, per user, with expiry), `Ban` (by a moderator or admin)
- `Friendship`

## Roles

| Role | Can |
|---|---|
| `USER` | chat, DM, react, report, edit/delete own messages, manage own profile and friends |
| `MODERATOR` | everything a user can, plus delete any message, handle reports, **mute** a user for a duration, **ban/unban** |
| `ADMIN` | everything a moderator can, plus manage roles and manage interest categories |

## Location privacy

Modes:

1. `SHIFTED`: the public position is the real one moved by a random 5-10 km offset.
2. `REGION_ONLY`: only the region (and country) is visible.
3. `ANONYMOUS`: no location at all.

Rules to stop triangulation by refreshing:

- The shifted position is generated **once and stored** (`publicLatitude`, `publicLongitude`). Reads always return the stored value, never a fresh random one.
- It is regenerated only when the real position moves more than 10 km from the one it was generated for, with at most one location update per 24 hours.
- The real position is never returned by any endpoint.

## Author badges in chats

The label next to a message author is computed from the author's location and the room:

| Author | Where | Label |
|---|---|---|
| Anonymous | any country or region chat | `Foreigner` |
| Same country as the room | country chat | `Connational` |
| Different country | country or region chat | `Foreigner` |
| Same country, different region | region chat | demonym, e.g. `Italian` (REST Countries provides demonyms) |
| Same region | region chat | `Local` |
| Any non-anonymous author | global chat | their demonym (`Italian`) |
| Anonymous | global chat | `Anonymous` |

Labels are computed when reading, so a user who switches to anonymous is hidden in old messages too.

## Open assumptions

- A mute targets a person and applies everywhere (not per room).
- Interest chats are global only for now; the model leaves room for per-country interest chats later.
- Chat starts as REST (fetch messages); WebSocket is added as an extra.

## Roadmap

1. Skeleton (done): Maven, config, health, security stub
2. Entities and seed data (countries, regions, rooms from REST Countries)
3. Auth: register, login, JWT filter, roles
4. Users and profile image (local storage or Cloudinary)
5. Location modes, geocoding with Nominatim, nearby users
6. Rooms and messages (REST), badges, pagination
7. DMs, friends, reactions, reports
8. Moderation: mute, ban, report handling
9. Global error handling and validation pass, security hardening
10. Statistics and complex queries, tests
11. Extras: WebSocket, GraphQL, rate limiting
12. Final README, Postman collection, oral preparation
