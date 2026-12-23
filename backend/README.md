# WorkSphere — Backend

This directory is reserved for the **Java Spring Boot + Maven** REST API application.

**Current Status:** Day 1 package scaffolding only. REST API implementation begins on **Day 3**.

## Planned Structure

```text
backend/
└── src/
    ├── main/
    │   ├── java/com/worksphere/
    │   │   ├── config/      # CORS & application configuration
    │   │   ├── controller/  # TaskController (GET/POST /api/tasks)
    │   │   ├── model/       # Task model & error response DTOs
    │   │   ├── repository/  # Optional storage abstraction (MySQL/JPA ready)
    │   │   └── service/     # TaskService (in-memory collection for Week 1)
    │   └── resources/       # application.properties
    └── test/
        └── java/com/worksphere/  # Unit & API tests
```

See [../docs/ARCHITECTURE.md](../docs/ARCHITECTURE.md) and [../docs/DATABASE_DESIGN.md](../docs/DATABASE_DESIGN.md) for API contract and future MySQL schema specifications.
