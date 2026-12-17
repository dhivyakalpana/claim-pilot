# ClaimPilot – Agentic Insurance Claims Platform

A multi-agent claims platform: six Spring Boot microservices (orchestrator + intake, coverage, fraud, valuation and
decision agents) talking over Kafka, with saga-style orchestration, idempotent event handling, RAG over policy clauses
in pgvector, human-in-the-loop approval, an audit trail, JWT/RBAC security and a React dashboard with live progress over SSE.

**Stack:** Java 21, Spring Boot 3.3, Kafka (KRaft), PostgreSQL 16 + pgvector, Redis, React (Vite), Gemini API, Docker Compose.

## Run

```bash
cp .env.example .env     # set DB_PASSWORD, JWT_SECRET (>= 32 chars), ADJUSTER_PASSWORD; optionally GEMINI_API_KEY
docker compose up --build
```

Open http://localhost:8080 (change with `WEB_PORT`).

- Register a claimant account in the UI and submit a claim.
- Sign in as `adjuster` (password = `ADJUSTER_PASSWORD`) to review claims that need a human decision.
- First start takes a few minutes: Maven downloads dependencies once per service image.

## Architecture

```
React ──REST/SSE──> orchestrator ──cmd.*──> intake → coverage → fraud → valuation → decision
                         ▲                     (each agent replies on evt.*)             │
                         └─────────────────────────────── evt.* ◄──────────────────────┘
```

| Service | Role |
|---|---|
| orchestrator | REST API, JWT/RBAC, claim state machine, audit trail, SSE. Sends one command per step and applies the reply. |
| intake-agent | Gemini extracts incident type/date/summary; keyword rules if Gemini fails. |
| coverage-agent | RAG: pgvector similarity over policy clauses (Gemini embeddings, cached in Redis), full-text fallback. **Rules** decide coverage from the matched clause. |
| fraud-agent | Transparent rule-based score 0–100 with flags (no LLM, so it is explainable). |
| valuation-agent | `payable = min(claimed, limit) − deductible`. |
| decision-agent | **Business rules** pick APPROVE / REJECT / REFER; Gemini only writes the explanation (template fallback). |

Decision rules (defaults, configurable): not covered → reject; coverage undetermined → refer; fraud score ≥ 60 → refer;
payable above 5,000 → refer; nothing payable → reject; otherwise approve. "Refer" waits for an adjuster in the UI.

**Reliability:** replies carry a deterministic `messageId` (`claimId:STEP`); the orchestrator records processed ids in
Postgres and ignores duplicates and out-of-order replies. Optimistic locking (`@Version`) guards claim updates.
A failed agent marks the claim `FAILED` with the error in the audit trail.

## Security

- Passwords are BCrypt-hashed; JWTs are signed with `JWT_SECRET` (the app refuses to start without a strong one).
- Self-registration only creates `CLAIMANT`s. The `adjuster` account exists only if `ADJUSTER_PASSWORD` is set.
- Claimants can only read their own claims; only `ADJUSTER`/`ADMIN` can call `PUT /api/claims/{id}/review`.
- The SSE endpoint accepts the token as a query parameter because browsers' `EventSource` cannot send headers; keep the
  site behind HTTPS and keep access logs for `/api/claims/stream` out of long-term storage.

## API (orchestrator)

| Method | Path | Notes |
|---|---|---|
| POST | `/api/auth/register`, `/api/auth/login` | returns `{token, username, role}` |
| POST | `/api/claims` | submit; returns 202 and processing continues asynchronously |
| GET | `/api/claims`, `/api/claims/{id}` | list / detail with agent results and audit trail |
| GET | `/api/claims/stream?token=` | Server-Sent Events, event name `claim` |
| PUT | `/api/claims/{id}/review` | adjuster only: `{approve, note}` |

## Production notes

- Single-broker Kafka and single-node Postgres are for a demo/small deployment; use managed Kafka/Postgres and
  replication factor ≥ 3 for real workloads.
- Gemini model names change; override `GEMINI_MODEL` / `GEMINI_EMBEDDING_MODEL` if a default is retired. If the
  embedding dimension changes, update `vector(768)` and `gemini.embedding-dims` together.
- Sample policy clauses are in `coverage-agent/src/main/resources/db/migration/V1__policy_clauses.sql`; replace with real wording.
- This project was written without the ability to compile or run it in the authoring environment: run
  `docker compose up --build` once and check the logs before relying on it.
