# Phase 2 – Database and persistence implementation

## Scope

This phase creates the first versioned PostgreSQL schema and Java persistence mappings. It does not yet implement REST business endpoints, authentication/JWT, workflow transitions, or finance batch logic.

## Data model

- `departments` → `employees`
- `users` → `employees`
- `employees` → `expense_claims` → `expense_items` and `invoices`
- `expense_claims` → `approvals`
- `audit_logs` records entity/action history
- `reimbursement_batches` → `reimbursement_items` → `expense_claims`

The database enforces role/status/category-independent core integrity with foreign keys, uniqueness, numeric checks, and status checks. Workflow transition rules will be enforced in the service layer in a later phase; a database CHECK constraint alone cannot safely enforce transition history.

## Apply locally (Windows PowerShell)

From `spring-expense-service`, set the environment variables in the same terminal used to run Maven:

```powershell
$env:DATABASE_HOST = "127.0.0.1"
$env:DATABASE_PORT = "5432"
$env:DATABASE_NAME = "expense_management"
$env:DATABASE_USERNAME = "expense_app"
$env:DATABASE_PASSWORD = "<your actual expense_app password>"
mvn clean verify
mvn spring-boot:run
```

Flyway should report that version 1 was applied. Hibernate should complete schema validation. Then verify:

```powershell
Invoke-RestMethod http://localhost:8080/actuator/health
```

## Verify tables

In a separate terminal:

```powershell
psql -h 127.0.0.1 -p 5432 -U expense_app -d expense_management
```

Then run:

```sql
\dt
SELECT installed_rank, version, description, success FROM flyway_schema_history ORDER BY installed_rank;
SELECT table_name FROM information_schema.tables WHERE table_schema = 'public' ORDER BY table_name;
```

Expected: ten application tables plus `flyway_schema_history`.

## Important

- Flyway is now enabled. Do not manually create tables already defined in migration V1.
- Never edit V1 after it has been applied; add V2 for future schema changes.
- `ddl-auto: validate` is intentional: Hibernate validates mappings but never mutates the schema.
- The H2 test only checks Spring context wiring; real migration verification must use PostgreSQL.
- Do not put the database password in Git, README files, screenshots, or chat.
