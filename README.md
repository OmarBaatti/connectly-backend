# Connectly

Connectly is a location-aware community backend. Users meet in a global chat, in one chat per
country and region, and in interest-based chats (readers, IT, fitness, ...), and can chat
privately. Each user decides how much of their location is visible: shifted by 5-10 km,
region only, or fully anonymous.

Final project for the Backend Programming course (Spring + PostgreSQL).

> Status: domain model, startup data and authentication are in place; chat endpoints come next. Features are added phase by phase, see [docs/DESIGN.md](docs/DESIGN.md).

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
| `CLOUDINARY_CLOUD_NAME` / `CLOUDINARY_API_KEY` / `CLOUDINARY_API_SECRET` | only for `cloudinary` | - | Cloudinary credentials |

Profile images work out of the box with `STORAGE_PROVIDER=local`, so nobody needs an external
account to run the project. Switch to `cloudinary` by filling in the three keys.

## Startup data

On first start the app creates the global chat room, the 250 countries (fetched from apicountries.com with a bundled fallback) and about 3,860 regions (bundled GeoNames data), each with its chat room, and the interest categories with their rooms. Running it again changes nothing.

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

Planned: see [docs/DESIGN.md](docs/DESIGN.md) for the full list and roadmap.

## API

| Method | Path | Access | Description |
|---|---|---|---|
| POST | `/api/auth/register` | public | Create a user account, returns a JWT |
| POST | `/api/auth/login` | public | Returns a JWT |
| GET | `/api/auth/me` | authenticated | The current user |

Import [postman/Connectly.postman_collection.json](postman/Connectly.postman_collection.json) into Postman: "Login" stores the token for the other requests.

## Credits

Region names come from [GeoNames](https://www.geonames.org), licensed under CC BY 4.0.
