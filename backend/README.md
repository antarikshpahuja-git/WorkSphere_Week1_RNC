# WorkSphere — Backend

Spring Boot REST API for **WorkSphere** (Week 1 — Day 3 deliverable), built with Maven and Java 26 (`spring-boot-starter-parent` `4.2.1`).

## Run Locally

```bash
cd backend
mvn spring-boot:run
```

The API starts on `http://localhost:8080`.

## Build & Test

```bash
mvn test
mvn clean package
```

## Endpoints

| Method | Path | Description | Success | Errors |
| :--- | :--- | :--- | :--- | :--- |
| `GET` | `/api/tasks` | Retrieve all tasks | `200 OK` | `500 Internal Server Error` |
| `POST` | `/api/tasks` | Validate and create a new task | `201 Created` (`Location` header set) | `400 Bad Request`, `500 Internal Server Error` |

### Sample Request (`POST /api/tasks`)

```json
{
  "title": "Prepare Week 1 API demo",
  "description": "Verify GET and POST /api/tasks in Postman and React Kanban board.",
  "assignedTo": "Aarav Mehta",
  "project": "Cloud Customer Portal",
  "priority": "HIGH",
  "status": "TODO",
  "dueDate": "2027-01-12"
}
```

Allowed values:
- `priority`: `LOW`, `MEDIUM`, `HIGH`
- `status`: `TODO`, `IN_PROGRESS`, `DONE`
- `dueDate`: ISO-8601 (`YYYY-MM-DD`)

## Persistence Limitation (Week 1)

This backend uses a thread-safe **in-memory repository** (`InMemoryTaskRepository`) seeded with 9 realistic sample tasks matching the frontend prototype. **Data is NOT permanently persisted**—any tasks created via `POST /api/tasks` disappear when the Spring Boot application restarts.

A normalized MySQL 8.x schema is documented in [../docs/DATABASE_DESIGN.md](../docs/DATABASE_DESIGN.md) for future Spring Data JPA integration.

## CORS Configuration

Local Vite origins (`http://localhost:5173`, `http://127.0.0.1:5173`) are configured via `app.cors.allowed-origins` in `src/main/resources/application.properties`.

## Postman Collection

Import [../docs/WorkSphere_API.postman_collection.json](../docs/WorkSphere_API.postman_collection.json) into Postman to run positive and negative API tests against `http://localhost:8080`.
