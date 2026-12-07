# Cognidesk AI

**AI-Powered Customer Support Agent**

[![CI](https://github.com/viveksadhu9725/ai-helpdesk/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/viveksadhu9725/ai-helpdesk/actions/workflows/ci.yml?query=branch%3Amain)

A role-aware support-ticket platform with SLA target tracking and native Spring Boot RAG (Retrieval-Augmented Generation): admin-managed Knowledge Base ingestion (`.pdf`, `.txt`, `.md`), pgvector + full-text hybrid search, grounded Gemini AI responses with verified citations, and a React + TypeScript web application.

## What Is Implemented

### Core Helpdesk & Security
- **Authentication & Sessions:** Registration, login, logout, and password change backed by BCrypt hashes, stateless JWT access tokens, and rotating `HttpOnly` (`SameSite=Strict`) refresh cookies with reuse detection and login/password rate limiting.
- **Role-Based Access (`CUSTOMER`, `AGENT`, `ADMIN`):** Admin user management (search/filter/paginate, create users, change roles, enable/disable accounts) with last-active-admin protection.
- **Tickets & SLA Policies:** Ticket creation (`HD-...` numbers), customer close/reopen, agent/admin ticket queue filters/sorting/pagination, status workflow transitions, agent assignment, priority/category updates, admin-managed categories, SLA first-response and resolution targets per priority, and admin runtime settings.
- **OpenAPI / Swagger UI & Health:** `/v3/api-docs`, `/swagger-ui.html`, `/actuator/health`, and `/actuator/info`.

### Native RAG & AI Support Assistant
- **Knowledge Base Ingestion (`/api/v1/kb/documents`, Admin-only):** Upload `.pdf` (Apache PDFBox), `.txt`, and `.md` files with SHA-256 deduplication, section-aware text chunking, activate/deactivate lifecycle controls, chunk inspection, and cascade deletion.
- **Hybrid Vector + Keyword Retrieval (`pgvector` + PostgreSQL FTS):** 768-dimensional HNSW cosine similarity search combined with PostgreSQL `tsvector` GIN full-text search via Reciprocal Rank Fusion (RRF), scoped per document's recorded embedding provider/model/dimension (`V10`) so incompatible vector spaces never mix.
- **Grounded AI Assistant (`POST /api/v1/ai/ask`):** Authenticated users can ask support questions and receive conversational answers grounded strictly in retrieved Knowledge Base chunks (`GeminiGroundedAnswerGenerator` via `com.google.genai:google-genai`, or deterministic `LocalExtractiveAnswerGenerator` when `LLM_PROVIDER=fake`) with database-verified source citations (`CitationMapper`) and clear insufficient-context declines.

### Frontend Web Application (`frontend/`)
- React 19 + TypeScript + Tailwind CSS v4 + React Router v7 + TanStack Query v5 SPA with dedicated Customer, Agent, and Admin workspaces, **Knowledge Base** management UI (`/admin/knowledge-base`), and **AI Assistant** chat interface with citations (`/assistant`).

### Planned / Future Enhancements
- Ticket comments/notes, outbound SMTP email notifications, audit logs, reporting dashboards, Ollama HTTP provider implementation, and production container Dockerfiles.

## Tech Stack

| Area | Choice |
|---|---|
| Backend | Java 21, Spring Boot 4.2.0 (Web MVC, Security, OAuth2 Resource Server JWT, Data JPA, JDBC, Validation, Actuator), Flyway (`V1`–`V10`), springdoc-openapi 3.2.1, Apache PDFBox 3.0.4 |
| AI / RAG | Official Google GenAI Java SDK (`com.google.genai:google-genai:2.7.0`), `gemini-3.5-flash-lite`, `gemini-embedding-2` (768-dim MRL), plus offline deterministic `fake` fallback |
| Database | PostgreSQL 17 + pgvector 0.8 (`vector(768)` HNSW index + `tsvector` GIN index) |
| Frontend | React 19, TypeScript 5.8, Vite 6, Tailwind CSS 4, React Router 7, TanStack Query 5, Lucide Icons |
| Testing | JUnit 5, Mockito, AssertJ, Testcontainers (PostgreSQL + pgvector), Vitest, React Testing Library |
| Delivery | Docker Compose (local infrastructure), GitHub Actions CI, Dependabot |

## Architecture

```mermaid
flowchart LR
  U[Browser: React SPA] -->|HTTPS /api/v1 (same origin in prod / Vite proxy in dev)| B[backend: Spring Boot 4.2 REST API & Native RAG]
  B -->|JDBC + Flyway V1..V10| P[(PostgreSQL 17 + pgvector 0.8)]
  B -->|Google GenAI Java SDK (or offline fake mode)| G[Gemini API: gemini-3.5-flash-lite & gemini-embedding-2]
```

## Run Locally

### 1. Local Infrastructure (Docker Desktop)

Start PostgreSQL (`5433` on host -> `5432` in container) and Mailpit (`1025` SMTP / `8025` Web UI):

```powershell
Copy-Item .env.example .env
# Generate a 64-byte base64 JWT_SECRET in PowerShell and set it + ADMIN_PASSWORD in .env
docker compose up -d --wait
docker compose ps
```

Stop containers anytime without losing database data with `docker compose down`. Full setup details are in [`docs/DEVELOPMENT.md`](docs/DEVELOPMENT.md).

### 2. Backend (`backend/`)

Requires Java 21+:

```powershell
cd backend
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"   # http://localhost:8080
```

Build and test commands:

```powershell
cd backend
.\mvnw.cmd test               # Unit + Testcontainers integration tests (requires Docker)
.\mvnw.cmd package -DskipTests # Builds backend/target/helpdesk-backend-0.0.1-SNAPSHOT.jar
.\mvnw.cmd -B verify          # Compile, all tests, JaCoCo coverage report, and JAR
```

### 3. Frontend (`frontend/`)

Requires Node.js 20+ (CI uses Node 22):

```powershell
cd frontend
npm ci
npm run dev                   # Vite dev server on http://localhost:5173 (proxies /api & /actuator to :8080)
```

Typecheck, test, and production build commands:

```powershell
cd frontend
npm run typecheck             # tsc -b --noEmit
npm test                      # vitest run
npm run build                 # Builds static production bundle into frontend/dist/
```

## Production Deployment Preparation

The application is prepared for repository publishing and production configuration, while container Dockerfiles and live cloud deployment URLs are not added yet:

1. **Activate the `prod` profile (`SPRING_PROFILES_ACTIVE=prod`):** Removes local dev database defaults (`application-prod.yml` requires `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` via environment variables).
2. **Required production secrets & environment variables:**
   - `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` (PostgreSQL 17+ with `pgvector` extension enabled; Flyway applies migrations `V1`–`V10` on startup)
   - `JWT_SECRET` (base64-encoded 256-bit+ random secret; never reuse local secrets)
   - `LLM_PROVIDER=gemini` and `GEMINI_API_KEY` (plus optional `GEMINI_CHAT_MODEL`, `GEMINI_EMBED_MODEL`, `GEMINI_TIMEOUT_MS`), or `LLM_PROVIDER=fake` for offline/demo deployments
   - `ADMIN_EMAIL` and `ADMIN_PASSWORD` on initial bootstrap when no active admin account exists yet
3. **HTTPS & Same-Origin Reverse Proxy:** In production (all profiles except `dev` and `test`), the `helpdesk_refresh` cookie is issued with `Secure` (`HTTPS` only) and `SameSite=Strict`, and the Vite dev proxy in `frontend/vite.config.ts` does not run on static `frontend/dist/` builds. Serve `frontend/dist/` and reverse-proxy `/api/**` (and `/actuator/health` if desired) to the Spring Boot backend on `:8080` under the same HTTPS origin.
4. **Re-indexing Note on Provider Switch:** If any Knowledge Base documents were uploaded under `LLM_PROVIDER=fake` prior to switching to `LLM_PROVIDER=gemini` (or vice versa), delete and re-upload those documents in Admin **Knowledge Base** so their chunks are indexed with the active embedding model.
5. **OpenAPI Visibility:** `/swagger-ui.html` and `/v3/api-docs` are enabled by default for demo visibility; disable them via `SPRINGDOC_API_DOCS_ENABLED=false` and `SPRINGDOC_SWAGGER_UI_ENABLED=false` if API docs should not be public.

## Documentation

- API reference: [`docs/API.md`](docs/API.md)
- Local development & CI guide: [`docs/DEVELOPMENT.md`](docs/DEVELOPMENT.md)
- Architectural decisions: [`docs/DECISIONS.md`](docs/DECISIONS.md)

## License

[MIT](https://github.com/Sudhagupta92/Cognidesk-AI/blob/main/LICENSE) © 2026 Sudha Kumari
