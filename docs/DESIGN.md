# Connectly design notes

Decisions taken and the reasons behind them, the status against the exam requirements, and what was left out on purpose.

## Exam requirements checklist

| Requirement | Plan | Status |
|---|---|---|
| Spring + PostgreSQL | Spring Boot 4.1, PostgreSQL | done |
| 8+ tables with meaningful relations | 20 tables, see Domain model | done |
| At least one inheritance hierarchy | `ChatRoom` and `Message` hierarchies (JOINED) | done |
| User management with updatable profile image | users + image upload | done |
| Consistent REST APIs | DTO records, one error format, page and cursor pagination, Swagger | done |
| JWT auth, 3+ roles | `USER`, `MODERATOR`, `ADMIN` | done (URL rules, rank checks, per-owner checks) |
| Queries: filter, sort, aggregate, combined | nearby (haversine), room search, inbox (LATERAL), reaction counts, user search with computed columns, and seven statistics endpoints (GROUP BY, COUNT DISTINCT, generate_series, scalar subqueries) | done |
| Validation and error handling | Bean Validation + `@RestControllerAdvice` | done |
| 2+ third-party APIs used in real logic | apicountries.com (countries), Nominatim (regions, geocoding), Cloudinary (optional) | done: countries and Nominatim run for real; Cloudinary is written against the official SDK but was never run against an account (no keys) |
| GitHub repo + README | README with overview, run instructions (Docker and local), variables, features | done |
| Postman collection covering everything | 109 requests that run top to bottom with three users; verified with Newman, also against a fresh Docker deployment | done |
| Extras | GraphQL, rate limiting, statistics | done (WebSocket chat skipped) |

## Domain model

- `User`: email, password hash, name, surname, username, registration date, profile image URL, role, location settings
- `UserLocation` (or embedded): real position (never exposed), **stored public position**, location mode, region, country
- `Country`: seeded at startup from apicountries.com (bundled snapshot if the API is down); each has exactly one chat room (1:1)
- `Region`: all ~3,860 first-level divisions seeded from the bundled GeoNames snapshot; each has exactly one chat room (1:1). If a geocoded region is not in the list it is created on demand together with its room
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
| Same country, different region | region chat | demonym, e.g. `Italian` (the countries API provides demonyms) |
| Same region | region chat | `Local` |
| Any non-anonymous author | global chat | their demonym (`Italian`) |
| Anonymous | global chat | `Anonymous` |

Labels are computed when reading, so a user who switches to anonymous is hidden in old messages too.

## Assumptions made along the way

- A mute targets a person and applies everywhere (not per room).
- Interest chats are global only for now; the model leaves room for per-country interest chats later.
- Chat starts as REST (fetch messages); WebSocket is added as an extra.

## Roadmap

1. Skeleton (done): Maven, config, health, security stub
2. Entities and seed data (done): 20 tables, global room, 250 countries and ~4,100 regions with rooms, 12 interest categories with rooms
3. Auth (done): register, login, JWT filter, roles, first admin from env, structured errors
4. Users and profile image (done): profile, password, image upload (local or Cloudinary)
5. Location modes, geocoding with Nominatim, nearby users (done)
6. Rooms and messages (done): room search, messages with cursor pagination, edit/delete, badges, mute check
7. DMs, friends, reactions, reports (done)
8. Moderation (done): mute, ban, report queue, user search, roles, categories
9. Statistics and complex queries (done)
10. Security hardening (done): CORS, rate limiting, security headers, Swagger authorization, dead-code and secrets sweep
11. Extras (GraphQL done; WebSocket not planned)
12. Docker, end-to-end Postman run, final README (done)

## Decisions log

- **Countries source.** The legacy REST Countries API (v3.1) has been shut down and its v5 replacement needs an API key, which would make the project harder to run. Countries come from apicountries.com (no key) with a snapshot in `src/main/resources/seed/countries.json` as fallback.
- **Regions come from GeoNames.** The admin1 codes file (CC BY 4.0) lists the first-level divisions of every country (Italy: its 20 regions; UK: England, Scotland, Wales, Northern Ireland). It is bundled in `src/main/resources/seed/regions.json` so seeding needs no network. Other free datasets mix regions with provinces and cities and would create meaningless rooms.
- **Seeding is idempotent.** It runs at every startup and only adds what is missing. `app.seed.enabled=false` turns it off (used by tests).
- **Schema management.** `spring.jpa.hibernate.ddl-auto=update` while the model is evolving, as in the course. Switching to Flyway migrations is an option before the final delivery.
- **Roles are read from the database on every request**, not trusted from the token. A promotion, demotion or ban therefore applies immediately, at the cost of one indexed lookup per request.
- **Same login error for unknown email and wrong password**, so the endpoint cannot be used to find registered emails.
- **Registration can only create `USER`.** The first admin comes from `ADMIN_EMAIL` / `ADMIN_PASSWORD` at startup; further role changes will be an admin endpoint.
- **New users start `ANONYMOUS`** with no location stored.
- **English everywhere.** The locale is fixed to English so validation messages do not depend on the server's OS language.
- **Shifted position.** Generated once, with a random 5-10 km offset in a random direction, and stored next to the real position. Every read returns the stored value. It is generated for every mode (hidden unless the mode is `SHIFTED`), so switching modes never creates a new sample. It is regenerated only if the real position moves more than 10 km from the stored one.
- **Position changes are limited to once per 24 hours.** Positions less than 1 km apart count as the same place (no cooldown, no geocoding call). Mode changes are free.
- **The real position is stored but never returned.** `DELETE /api/users/me/location` erases it.
- **Geocoding runs before any change is written**, so an unavailable service (503) or a position outside every country (400) leaves the stored location untouched. The request holds a database transaction during the call, which is acceptable at this scale; Nominatim is also throttled to one request per second as its policy requires.
- **Region matching ignores accents, case, punctuation and words like "Province of".** A geocoded region that still does not match a seeded one is created together with its chat room (for example Nominatim says "Trentino-South Tyrol" where GeoNames says "Trentino-Alto Adige").
- **Images are validated by their bytes**, never by filename or Content-Type; SVG is refused because it can carry scripts. Stored filenames are generated by the server.
- **Cloudinary** uses one public id per user and overwrites on re-upload. It is implemented against the official SDK but has not been run against a real account.
- **Room search is one native query** joining the base table and the four subtype tables, so each room reports its type, country, region or category and its activity in a single round trip (about 30 ms over 4,100 rooms). Filters are optional and bound as parameters; the search text is escaped so `%` and `_` match literally.
- **Two pagination styles.** Rooms use page numbers (a stable list, with totals). Messages use a cursor (`before` = id of the oldest message shown): a chat grows while it is read, and page numbers would repeat or skip messages.
- **Badges are computed on read, not stored.** Authors with no stored location count as anonymous. Per-country interest rooms follow the country-room rules.
- **Soft delete.** Deleting a message sets a flag; it disappears from listings, edits and counts, but stays in the database so reports can still point at it.
- **Mute is enforced on write.** A muted user can read but not post or edit. Creating mutes, bans and reports comes with the moderation phase.
- **Message content is stored as plain text**, trimmed, 1-2000 characters. Escaping for display is the client's job.
- **Anyone can message anyone**, friends or not. Friendship is a social feature, not a permission. Only the two participants can read a conversation; everyone else, moderators included, gets "not found", so ids reveal nothing.
- **Moderators never browse private chats.** They see a private message only if a participant reports it.
- **A pair of users has exactly one conversation.** The pair is stored with the smaller user id first and a unique constraint backs it up. Opening it again returns the same one (200 instead of 201).
- **The inbox uses a LATERAL subquery** for the last message of each conversation, so it takes one index lookup per conversation however long the chats are.
- **Reactions use a fixed set of ten emoji.** It keeps the picker predictable and stops the field being used to store arbitrary text. The heart is matched with or without its variation selector. Reacting is idempotent, and counts for a whole page of messages come from one `GROUP BY` query.
- **A mute blocks every kind of writing**: posting, private messages, editing and reacting. Reading is unaffected.
- **Friend requests are single rows.** A request to someone who already asked you accepts the existing request instead of creating a second one. Declining and cancelling delete the row, so either person can ask again later.
- **A user can have one open report per message**; after a moderator closes it they can report again. There is no unread tracking in the inbox.
- **Sanction rank rule.** A sanction needs the actor to rank strictly above the target (USER < MODERATOR < ADMIN), and nobody can sanction themselves. Without it a moderator could silence a colleague or the admin.
- **Staff areas are protected twice**: by URL (`/api/moderation/**` for moderators and admins, `/api/admin/**` for admins) and again inside the services, which check the actor's role and rank themselves.
- **Mutes and bans are history.** Lifting a mute ends it now; lifting a ban sets `liftedAt`. Rows stay, so the same person's record is visible with `activeOnly=false`. Muting twice creates two rows and the longest one counts.
- **A ban takes effect immediately**: the JWT filter checks for an active ban on every request, so the banned user's existing token stops working at once.
- **Report queue.** Open reports are worked oldest first; closed ones show most recently handled first. Each shows how many people reported the same message. Resolving with deletion also closes the other open reports on that message. The reported text stays visible to moderators even after deletion, as evidence.
- **User search for moderators** computes three values per user (banned, muted until, open reports) in an inner query so the outer query can filter and sort on them. Emails and real names are not exposed to moderators.
- **Roles.** Only admins change roles, never their own, which guarantees at least one admin remains.
- **Categories and rooms are a pair.** Creating a category creates its global chat room, renaming renames both, and deleting is refused (409) if anyone ever wrote in the room, so no conversation is lost.
- **Statistics are read-only native SQL**, one repository, no caching: each endpoint answers in about 10 ms on 4,100 rooms. Dates are UTC and deleted messages never count anywhere.
- **Time series have no gaps.** `generate_series` produces every day of the range and the data is left-joined onto it, so quiet days appear as zeros and a client can chart the result directly.
- **"Last N days" is a rolling window of N x 24 hours** for rankings, and N calendar days (today included) for daily series.
- **Public statistics are aggregates only.** The country statistics count just users who chose to show a location (anonymous users are excluded), and the top-poster list leaves out banned users.
- **Two dashboards for staff.** The moderation one shows the report backlog, how old the oldest report is, average resolution time and each moderator's workload; the admin one shows platform totals, role and privacy-mode distribution, and 30-day growth.
- **Rate limiting is a sliding window kept in memory.** No extra dependency and easy to explain: each key remembers its recent hit times and is refused once it has `limit` of them inside the window; refused requests do not extend the block. The cost is that counters are per process (a second server would need a shared store such as Redis) and are lost on restart.
- **Who is limited by what.** Login and registration by client address (there is no user yet), everything else by user with the address as fallback. A general 600 per minute rule sits behind the specific ones. Preflight requests are never counted.
- **Per-account login lockout.** Five failures for one email in 15 minutes block further logins for that email, correct password included, until the oldest failure ages out; success clears the count. The known cost is that someone can lock a known email on purpose; the alternative is unlimited password guessing from many addresses.
- **`X-Forwarded-For` is ignored by default.** Trusting it when no proxy sets it would let any client pick its own address and dodge the limits, so it needs `TRUST_FORWARD_HEADERS=true`.
- **CORS without credentials.** The token travels in the Authorization header, so cookies and CSRF tokens are not involved and credentials stay disabled. `Retry-After` is exposed so a frontend can read it.
- **Strict content policy for the API, relaxed for Swagger.** JSON responses never load anything, so `default-src 'none'` costs nothing; Swagger UI needs inline scripts, so only its paths are exempt.
- **Short access token plus a revocable refresh token.** The access token (JWT, 15 minutes) is checked without touching the database apart from the per-request user reload; the refresh token is the long-lived part and the only one that can be revoked. It is an opaque random value rather than a second JWT, because it must be revocable and a JWT would need a deny-list to be.
- **Rotation with theft detection.** Each refresh replaces the token with a new one in the same family. A token that is used again after it was replaced means two parties hold it, so the whole family is revoked and both must log in again. A 10-second grace window avoids punishing the honest case of two browser tabs refreshing together. Without the grace the second tab would log the user out.
- **Only a hash is stored.** A leaked copy of the table cannot be used to log in, the same reasoning as for passwords (SHA-256 is enough because the value is 256 bits of randomness, not a guessable password).
- **The refresh token lives in an `HttpOnly` cookie, the access token in memory.** Scripts cannot read the cookie, so an injected script cannot steal a long-lived login; `SameSite=Strict` and `Path=/api/auth` keep it from being sent anywhere else. The price is that the frontend and API must share an origin; the alternative (cookie across origins) needs credentialed CORS and CSRF protection.
- **Ending sessions.** Logout, a password change and a ban all revoke refresh tokens. The access token already issued lives out its 15 minutes, except for bans, which are checked on every request.
- **GraphQL is a second front door, not a second implementation.** The resolvers are thin: they call the same services as the REST controllers, so there is one place for each rule (validation, ownership, mutes, bans). Adding GraphQL did not duplicate any business logic.
- **Schema design.** `Room` is an interface with four concrete types that mirror the JOINED hierarchy in the database; `SearchResult` is a union of people and rooms; `DateTime` is a small custom scalar; mutations take input types, and there is one batch mutation (1-10 messages, not atomic). The schema is split by topic (`schema`, `users`, `rooms`, `stats`, `search`) using `extend type Query/Mutation`, as the course recommends. Spring's startup report shows no unmapped fields.
- **`country` is nullable on every room type.** GraphQL rejects a query that asks for the same field with different nullability in fragments on sibling types, so a non-null `country` on some rooms and a nullable one on others made natural queries invalid.
- **Authentication is HTTP-level.** `/graphql` goes through the same JWT filter, so a missing token is a plain 401 before GraphQL runs. Resolvers receive the user with `@AuthenticationPrincipal`.
- **Errors keep their meaning.** One resolver maps the exceptions the services already throw to GraphQL errors: the five standard classifications plus `extensions.code`/`status` for the finer cases (409, 429), and `retryAfterSeconds` for rate limits. Unexpected exceptions are hidden by Spring.
- **GraphQL cannot be a way around the rate limits.** The HTTP filter sees only `POST /graphql`, so it applies one overall limit, and the chat mutations additionally call the same named per-user rules as REST by hand, sharing the counters.
- **Query depth is limited to 10** (graphql-java's `MaxQueryDepthInstrumentation`) and every list argument has a cap, since GraphQL lets a client shape the query.
- **Known cost:** fetching `messages` for many rooms in one query runs one query per room (the classic N+1). Page size caps and the depth limit bound it; a `@BatchMapping` would remove it if it ever mattered.
- **No subscriptions.** Live updates would need WebSocket support, which was left out of scope.
- **The Postman collection is a story, not a list.** It runs top to bottom with three people (main user, second user, admin), because many features need two parties (a friend request must be accepted by the recipient, a message cannot be reported by its author, moderation needs someone to sanction). Each request carries the right token through per-request or per-folder authorization, names and e-mails are generated per run, and requests that destroy something (delete message, cancel request) work on a throwaway copy so later steps keep their data.
- **The collection was run, not just written.** Newman executed it against the live app, which found two real problems (a fixed username that broke the second run, and an order in which a delete came before a read that needed the data). The final collection passed three runs in a row against one database and once against a brand-new database in Docker.
- **Docker.** A multi-stage `Dockerfile` (JDK to build, JRE to run, as a normal user) and a `docker-compose.yml` with PostgreSQL and the app. The database waits for its health check before the app starts, is not published to the host, and the settings come from the same `.env` file as a local run. The placeholders in `.env.example` are enough to start the stack, which was checked.
- **Tests need a database.** The integration tests run against the real PostgreSQL from `.env` and roll back, instead of an embedded database, so native SQL (haversine, LATERAL, generate_series) is tested for real. The cost is that `./mvnw test` needs that database to be reachable; Testcontainers would remove the requirement.
- **Hibernate manages the schema** (`ddl-auto=update`), as in the course. Flyway migrations would be the next step for a real deployment. On an empty database the log shows harmless warnings about constraints that do not exist yet.
- **Left out on purpose:** WebSocket chat and GraphQL subscriptions (not in the course), a shared store for rate limits, an unread counter for private messages, e-mail verification and password reset (they need a mail service).
- **A hostile-input run drove the last hardening round.** A script sent 359 malformed and malicious requests (broken escapes, NUL and control characters, oversized and nested bodies, huge ids, strange headers, broken uploads, GraphQL abuse). It found five real problems, all fixed and covered by tests: a lone `%` in a query string gave a `500` (the container's decoder threw before Spring could answer); Tomcat's own HTML error pages disclosed the exact server version; a NUL character in a message produced a confusing `409` instead of a `400`; a broken multipart upload gave a `500`; a direct request to `/error` returned a strange `500`. The same script now finds nothing.
- **Reject rather than clean.** Text with control characters is refused instead of silently altered, because silently changing what a person wrote is surprising and hides attacks. `PlainText` is one constraint reused by every request type and by hand for GraphQL arguments. HTML is deliberately not stripped: the right protection is escaping on output, which React does by default, and stripping would also corrupt legitimate text such as "a < b".
- **A guard filter sits before everything else.** Malformed URLs and oversized bodies are cheapest to refuse before authentication, parsing or any database work. The body limit relies on the declared length; chunked bodies are refused with 411 because their size could not be bounded.
- **Tomcat's error page is replaced, not hidden.** A valve renders container-level errors in the same JSON shape, so there is one error format everywhere and no server fingerprint.
- **The audit log is separate from the application log.** One logger named `audit`, one line per event, only identifiers and counts, never texts or secrets, with client-supplied values stripped of line breaks and capped in length.
- **Placeholders warn instead of failing.** The Docker quick start works with the example secrets, so refusing to start would make the project harder to try; a loud startup warning that names the setting (never the value) keeps the risk visible.
- **GraphQL has a breadth limit as well as a depth limit.** Depth alone does not stop a shallow query that repeats one field thousands of times under aliases.
- **A brittle test was fixed on the way:** one persistence test asserted that the messages table contained *exactly* two rows and broke as soon as any other test data existed; it now checks that its own rows are present.
- **The backend says which chat a map click opens; the polygons are the frontend's static files.** `GET /api/zones` returns the global room and every country with its room; `GET /api/zones/countries/{code}/regions` returns the regions that have a polygon, each with its room and polygon code. Shapes are large, never change and cache well, so they are files served by the web host, not API responses; the API stays small (about 20 KB for all countries).
- **Regions are linked to polygons by a `code`, not by name.** A nullable, unique `regions.code` holds the polygon's code. Matching names across datasets is unreliable (GeoNames says "Lombardy", Natural Earth "Lombardia"; only about half matched), so the link is made once, offline, by a build script in the frontend repo: first by the GeoNames code Natural Earth carries, then by name, then by position (the region whose cities fall inside the polygon). The seeder tags existing rows that have no code yet, so an existing database upgrades in place.
- **Same level as the user's region, or no polygons.** Natural Earth's "first level" differs from GeoNames' in some countries (110 Italian provinces against 20 regions). For each country the script tries Natural Earth's polygons as they are, grouped by its `region` field, or grouped by `geonunit`, keeps the cut that matches the backend best, and skips countries where none fits (Kenya, for instance). Drawing regions at a different level than the one users are placed in would be worse than a country that is one zone.
- **Polygons with no region become regions.** Where a polygon matched nothing it is added to the seed list with its own room, so everything drawn on the map has a chat; regions without a polygon stay in the database, without a code, and still work for location.
- **Map pins are grouped by the server, on a grid.** `GET /api/map/pins` takes the visible area and the zoom and returns at most 500 pins: a group of people close together becomes one pin with a count, one person comes with their id, name and photo. The grid cell is about 60 pixels wide at the given zoom (it halves with every zoom step), so the picture looks the same at every level and the answer stays small however many users there are; one SQL `GROUP BY` does the work and an index on mode and public position serves the area filter. Grouping in the browser would have meant sending every position to everyone.
- **The same privacy rule as "people near me".** Only people in the `SHIFTED` mode appear, only at their stored shifted point (a group at the average of those), and banned users are left out; the real position is not even selected by the query. The caller is left out too, because the frontend draws their own highlighted pin from their own location settings.
- **Areas may cross the date line.** A west edge east of the east edge means the area wraps around, and the query switches from `BETWEEN` to an `OR`; the frontend wraps the longitudes the map reports (which can be 190 or -400 after dragging around the world).
- **Online status is "seen in the last two minutes", kept in memory.** Every authenticated request notes its user, so no separate heartbeat is needed: the app already talks to the server every few seconds while it is open. Nothing is written to the database per request, a restart starts with nobody online, and, like the rate limiter, it would need a shared store with several servers. The WebSocket phase can replace it with real connections.
- **Two visibility settings, both default on.** `listed` decides whether someone is in the people list, `showOnline` whether others see their online status. Hiding from the list does not hide the person: their messages and profile page are unchanged, because the list is discovery, not identity. Someone who hides their status never counts as online, in the dot, in the ONLINE filter or on their profile, even while they are.
- **The people list follows the map's privacy rules, in one query.** An inner query builds a row per listed, unbanned user with only what a stranger may see (the place for modes that share it, the point only for shifted pins) and the outer query applies the scope, ordering and paging; a search text only ever reaches the database as a bound parameter with `%` and `_` escaped. Distances are measured from the caller's real position, which is used inside the query and never returned. Online people come first because that is what someone opening the list wants.
- **Test data in the shared development database.** The new tests give people made-up names and place them in a remote corner of the Pacific, and use country codes reserved for private use, so the real data already in the database cannot show up in, or collide with, a test. (A test built on real Italian places had already failed once because of real users near Rome.)
- **A subject's icon is an emoji, then an image, then a letter.** Every seeded subject starts with a default emoji (the seeder fills it in for existing rows too, but never over an uploaded image), and an admin can upload an image that replaces it; the frontend falls back to the first letter when there is neither. Emojis need no storage, work offline and are visible straight away, which is why they are the default rather than bundled image files.
- **Storage grew an "image kind".** Subject icons reuse the same upload validation (type read from the file's bytes, 5 MB, SVG refused) and the same two storage back ends as profile pictures. The storage interface now takes a kind (profile or category) next to the owner id, so subject 7 and user 7 get different folders and names and one can never overwrite the other; profile URLs did not change. Replacing or removing an icon, or deleting its subject, deletes the old file.
- **Two steps to create a subject with an image.** The API creates the subject (JSON) and uploads its image in a second call, rather than one multipart request that mixes fields and a file. A failed upload leaves a working subject with its emoji, and the frontend's single form just makes both calls.
- **Unread messages are one date per person, not one flag per message.** A conversation stores when each of its two participants last opened it (`user_one_read_at`, `user_two_read_at`); a message is unread for someone if it is theirs to receive, not deleted, and newer than that date (or the date is empty). Marking a conversation read is one `UPDATE` of one column, and a message sent later is unread again with no bookkeeping. A row per message and reader would grow with every message for a question that is only ever asked as a count.
- **The numbers are computed in SQL, by the same rule in two places.** The inbox adds `unreadCount` to each row with a subquery, and `GET /api/notifications/summary` counts the same way across all conversations, so the badge and the list can never disagree. The summary is built to be asked every few seconds: three indexed counts and one mute lookup. Friend requests are counted for the addressee only; the sender is not notified of their own request.
- **Notifications are a count, not a stored feed.** Everything the bell shows (unread messages, waiting friend requests, an active mute) is already a fact in another table, so there is nothing to keep in sync and nothing to clean up. A stored notification list becomes worth building when events with no table of their own appear (a reaction to a message, a report decision); until then it would only duplicate data.
- **The socket carries notices, never content.** `/ws` tells a browser that something changed ("room 7", "conversation 42", "your lists") and the browser fetches it from the normal REST endpoints. Every permission check (private conversations, bans, mutes, rank rules) therefore stays in one place, a bug in the socket cannot leak a private message, and the polling the frontend already had keeps working as a fallback: it only slows down while the socket is connected.
- **Authentication is the first message, not the URL.** A browser cannot set an `Authorization` header on a WebSocket, and a token in the URL ends up in server and proxy logs. The client sends `{"type":"auth","token":...}` within 5 seconds or is closed; the token is checked like a REST request (valid, user exists, not banned). Origins are limited to the same list as CORS, messages are capped at 2,000 characters, and a slow client is dropped rather than queued without limit.
- **Events are published after the commit.** The services announce changes with Spring application events and a `@TransactionalEventListener` forwards them, so a browser that is told always finds the change when it asks, and a rolled-back request announces nothing. A browser watches one room at a time (the open chat); conversations and friend changes go to the people they concern, on every tab they have open.
- **Presence is now "connected or seen".** A connection and its pings mark the user online through the same `PresenceService`, which is still in memory; nothing changes for the rest of the app. Not covered yet: closing a socket when its user is banned (the next reconnect is refused) and a shared broker for several servers.
- **Deleting an account removes the person, not the rows others depend on.** Hard-deleting a user would have to cascade through messages, reactions, friendships, conversations, reports and the moderation log, and would leave holes in other people's conversations and in the history moderators rely on. Instead the user row becomes an anonymous stub (`deleted-<id>`, an unusable email and password, no names, no picture, `deleted_at` set), the person's messages are overwritten with "[deleted]" and flagged deleted, and their reactions, friendships, location and sessions are deleted. Nothing they wrote or that identifies them is kept; the id stays so reports and sanctions still point at something.
- **Four guards around deletion.** The password is asked again (a stolen session cannot delete the account), admins cannot delete themselves (the platform must keep one; another admin demotes them first), a banned user cannot leave to shed the ban, and the access token stops working at once because the authentication filter ignores deleted users. The stub is also left out of the people list, the map, moderator search and the admin totals, and its profile answers 404.
- **The export is the person's own data, including the real coordinates.** It lists the profile, the location settings (real and public coordinates, which are the person's own and appear in no response about anyone else), friendships and requests, every message they sent in rooms and conversations, and the reactions they gave. It is one JSON file with a `Content-Disposition` so a browser downloads it. Messages others sent to them are not included: they belong to the senders.
- **Interests are the subjects that already exist.** A person picks up to ten of the subjects (categories) that have a chat, in a `user_interests` table with a unique pair. Reusing them means "interested in chess" and "the chess chat" are the same thing, admins keep one list, and a profile can link to the chat. Deleting a subject removes it from the people who chose it, and deleting an account removes the person's interests.
- **People filters combine instead of choosing one scope.** The old `scope` (all, nearby, zone, friends, online) allowed one filter at a time; now a country, a region, a largest distance in kilometres, any of several interests, friends only and online only are independent conditions joined with AND (the old scopes still work and mean the same). A distance is measured from the caller's real position to the other person's shifted pin, as before, so the real position still never leaves the server, and it needs the caller to have set a location. "Interests" matches people who have any of the chosen subjects.
- **The map sends everyone once and the browser groups them.** `GET /api/map/people` returns every approximate pin (id, name, picture, shifted point; at most 20,000, privacy rules as before) and the web app builds the groups itself, so zooming and panning never wait for the network and a group always matches what is on screen. The old server-grouped `/api/map/pins` stays for clients that cannot do it. The answer is cacheable for 10 seconds and the app asks again at most every 15 seconds, and only when the map moves. When the number of people outgrows one answer, the server grouping or tiles come back.
- **Strangers can be switched off, friends cannot.** `allowStrangerMessages` (default on, so nothing changes for existing accounts) decides whether someone you have no relationship with may start a private chat with you. When it is off, only accepted friends can, and a pending request is not enough. Someone you already wrote to can always answer you, so turning it off never leaves a conversation you started unanswerable. The same rule runs in one place (`MessagePolicy`) when a chat is opened, when a message is posted and when a profile is read, so the profile can say `canMessage` and the app can show "only accepts messages from friends" instead of a button that would fail.
- **A reply is a pointer, not a copy.** `messages.reply_to_id` points at another message of the same room or conversation (checked when posting; a deleted or foreign target is refused). The response carries a short quote (author and the first 120 characters). If the original is deleted later the quote keeps only its id and a `deleted` flag, so deleting a message really removes what was said. Replies to private messages work the same way inside the conversation. Reading a page of replies loads each quoted message lazily (one small query each), which is fine at 30 messages per page.
