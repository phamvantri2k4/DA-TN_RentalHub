# Local database setup

RentalHub uses MySQL 8.0.16+ and Flyway as the schema source of truth. The
application does not create databases or change tables through Hibernate.

## Configure local environment

Create `rentalhub-be/.env` (this file is git-ignored) and set at least:

```properties
DB_URL=jdbc:mysql://localhost:3306/RentalHub?createDatabaseIfNotExist=true&serverTimezone=UTC
DB_USERNAME=root
DB_PASSWORD=your-local-password
SPRING_PROFILES_ACTIVE=dev
```

The app also requires its regular runtime secrets (JWT and OTP secrets); mail,
Supabase, payment and AI integrations can use their documented optional or
disabled settings when not needed locally. Do not commit `.env` or real secrets.

## Apply schema

Start MySQL, then start the backend from `rentalhub-be`. Flyway applies the
versioned files in `src/main/resources/db/migration` in order. The initial
migration includes the core schema and only small reference-data seeds
(amenities, utility types and geocoding aliases); it does not create demo users,
hostels, rooms, contracts or invoices. Configure the admin account through the
local `ADMIN_*` environment variables if the application bootstrap requires it.

The `dev` profile uses Hibernate `validate`: startup fails if entity mappings
drift from the migrated schema. Flyway validation is enabled and Flyway clean is
disabled. To change schema, add a new forward-only migration; do not edit an
already-applied migration and do not use `ddl-auto=update`.

## Data safety

This setup preserves existing rows. Do not use Flyway `clean`, drop the
`RentalHub` database, or truncate tables as part of routine cleanup. For
disposable test data, use a dedicated local test database and explicit fixture
scripts rather than reusing a database containing data you want to keep.

## Current schema notes

- Current migration head: `V33__RentalRequestReadFlag.sql`.
- Production configuration uses `ddl-auto=none`; local `dev` validates.
- Seeded data is limited to application lookup/reference entries.
- The migration chain is MySQL-specific (generated columns, checks, full-text
  indexes, views and triggers); H2 is not a reliable substitute for validating
  the real schema.
