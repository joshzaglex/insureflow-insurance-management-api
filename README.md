# InsureFlow: Insurance Management API

A REST API for managing customers, insurance policies and claims. It enforces business rules and status lifecycles on the server, so clients cannot put the data into an invalid state.

Built with Java 17, Spring Boot and MySQL as a backend portfolio project.

<!-- After you add the screenshots, uncomment this line:
![API overview](docs/images/01-overview.png)
-->

## Features

- **Customers:** register and look up customers, with unique email and phone number, and a minimum age of 18.
- **Policies:** create motor, health and property policies with system-generated policy numbers (for example `MOT-2026-001`). A policy moves through PENDING, ACTIVE, EXPIRED and CANCELLED. A customer cannot hold two overlapping PENDING or ACTIVE policies of the same type.
- **Claims:** submit claims against ACTIVE policies, then move them through review to approval or rejection. The incident date must fall inside the policy period and cannot be in the future.
- **Scheduled expiry:** a daily job marks ACTIVE policies past their expiry date as EXPIRED. Claim checks also look at the dates, so a late or failed job cannot let an expired policy receive claims.
- **Status lifecycles:** status changes happen only through action endpoints, never through a client-supplied status field. Invalid transitions return 422.
- **Pagination:** every list endpoint is paged, with a stable sort and a maximum page size.
- **Consistent errors:** every error uses one JSON shape, and status codes are used consistently (400, 404, 409, 422).
- **API docs:** OpenAPI with Swagger UI.

## Tech stack

| Area | Choice |
|---|---|
| Language | Java 17 |
| Framework | Spring Boot 4.1.2 (Web, Validation, Data JPA) |
| Database | MySQL 8.0 |
| ORM | Hibernate |
| Build | Maven (wrapper included) |
| API docs | springdoc-openapi (Swagger UI) |
| Testing | JUnit 5, Mockito, Postman collections |

## Business rules at a glance

| Area | Examples |
|---|---|
| Customers | Email and phone number must be unique. Phone number is 11 digits starting with 0. Customers must be 18 or older. |
| Policies | Always created as PENDING. Only valid transitions are allowed. No overlapping policies of the same type. |
| Claims | Only ACTIVE policies can receive claims. A claim cannot skip review. APPROVED and REJECTED are final. Rejecting needs a reason. |

The full rule list, transition tables, entity tables, diagrams and acceptance criteria are in [docs/business-rules.md](docs/business-rules.md).

## API overview

All paths start with `/api`.

| Method | Path | Purpose |
|---|---|---|
| POST | `/customers` | Register a customer |
| GET | `/customers/{id}` | Get one customer |
| GET | `/customers` | List customers (paged) |
| POST | `/policies` | Create a policy (starts PENDING) |
| GET | `/policies` | List all policies (paged) |
| GET | `/policies/{id}` | Get one policy |
| GET | `/customers/{id}/policies` | List a customer's policies (paged) |
| POST | `/policies/{id}/activate` | PENDING to ACTIVE |
| POST | `/policies/{id}/cancel` | PENDING or ACTIVE to CANCELLED |
| POST | `/policies/{policyId}/claims` | Submit a claim (starts SUBMITTED) |
| GET | `/claims/{id}` | Get one claim |
| GET | `/policies/{id}/claims` | List a policy's claims (paged) |
| POST | `/claims/{id}/review` | SUBMITTED to UNDER_REVIEW |
| POST | `/claims/{id}/approve` | UNDER_REVIEW to APPROVED |
| POST | `/claims/{id}/reject` | UNDER_REVIEW to REJECTED, with a reason |

### Pagination

List endpoints take `page` (zero-based, default 0) and `size` (default 20, maximum 100). A response looks like this:

```json
{ "content": [ ], "page": 0, "size": 20, "totalElements": 3, "totalPages": 1 }
```

Invalid values return 400.

### Error format

```json
{
  "timestamp": "2026-12-01T10:15:00",
  "status": 422,
  "error": "Unprocessable Entity",
  "message": "Cannot change claim from APPROVED to REJECTED",
  "path": "/api/claims/5/reject"
}
```

## Getting started

### Prerequisites

- Java 17
- MySQL 8.0 running locally on port 3306

### 1. Create the database

```sql
CREATE DATABASE insureflow_db;
CREATE USER 'insureflow_user'@'localhost' IDENTIFIED BY 'choose-a-password';
GRANT ALL PRIVILEGES ON insureflow_db.* TO 'insureflow_user'@'localhost';
```

The tables are created automatically on first start.

### 2. Set the credentials

The app reads the database user and password from environment variables, so no secrets are stored in the code.

PowerShell:

```powershell
$env:DB_USER = "insureflow_user"
$env:DB_PASSWORD = "choose-a-password"
```

macOS or Linux:

```bash
export DB_USER=insureflow_user
export DB_PASSWORD=choose-a-password
```

### 3. Run the app

```bash
./mvnw spring-boot:run
```

On Windows, use `.\mvnw.cmd spring-boot:run`.

The API is at `http://localhost:8080/api`.

### 4. Open the API docs

With the app running, open Swagger UI at [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html). You can try every endpoint from the page.

<!-- After you add the screenshots, uncomment these lines:
![Submit a claim](docs/images/02-submit-claim.png)
![Approve a claim](docs/images/03-approve-ok.png)
![Business rule enforced (422)](docs/images/04-approve-422.png)
![Pagination](docs/images/05-paging.png)
-->

## Running the tests

```bash
./mvnw test
```

The unit tests use JUnit 5 and Mockito with mocked repositories, so they need no database. They cover the claim and policy service rules.

The API collection, with a description and a saved example response on every request, is published here: [InsureFlow API on Postman](https://documenter.getpostman.com/view/52696386/2sBYPwYY5w). The same collection is in [docs/postman/](docs/postman/). Import it and run it in the Collection Runner against a local instance.

A larger regression suite, with assertions for every rule, is in [docs/postman/tests/](docs/postman/tests/).

## Project structure

```
src/main/java/com/joshua/insureflow
├── customer/     entity, repository, service, controller, DTOs
├── policy/       entity, status and type enums, repository, service, controller, expiry job, DTOs
├── claim/        entity, status enum, repository, service, controller, DTOs
├── exception/    custom exceptions, error response, global exception handler
├── config/       OpenAPI configuration
└── PageResponse  shared response type for paged lists
```

Each feature follows the same layers: controller (HTTP and validation), service (business rules), repository (database). Entities are never returned. Controllers return DTO records.

## Documentation

| File | Contents |
|---|---|
| [docs/business-rules.md](docs/business-rules.md) | Rules, transition tables, entities, diagrams, endpoint plan, acceptance criteria |
| [Published Postman docs](https://documenter.getpostman.com/view/52696386/2sBYPwYY5w) | Every endpoint with descriptions and example responses |
| [docs/postman/](docs/postman/) | Importable Postman collection, plus a regression suite in `tests/` |

## Known limitations and future work

- **No authentication or roles yet.** Spring Security with ADMIN, CUSTOMER and CLAIMS_OFFICER roles is future work.
- **Schema management:** the schema is created with `ddl-auto=update`. A real deployment would use Flyway or Liquibase migrations.
- **Time zone:** the claim date checks use the Africa/Lagos zone. The policy expiry job and policy number year still use the server's default zone, and should be moved to the same zone.
- **Claims are not limited or de-duplicated.** There is no coverage limit, approved amount or duplicate detection. A policy stays ACTIVE after a claim.
- **Offset pagination:** pages use offset-based paging. Rows added or removed while a client is paging can shift between pages.
- **Policy numbers** are generated from a count of existing numbers, so two policies created at the same instant could collide. The database's unique constraint prevents bad data, but a sequence table would be safer.
- **No CI pipeline yet.** GitHub Actions to build and test on every push is future work.
- **Run steps** need a local MySQL. A Docker Compose file would make setup a single command (future work).

## Author

Built by Joshua ([@joshzaglex](https://github.com/joshzaglex)).
