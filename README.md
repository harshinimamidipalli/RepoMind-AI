# RepoMind AI

RepoMind AI is a full-stack repository intelligence application for analyzing GitHub codebases, generating repository-specific reports, asking grounded code questions, and revisiting interview preparation material.

## Features

- User registration and login with BCrypt passwords and JWT authentication
- Public GitHub repository analysis and private-repository access with a PAT
- Repository metadata, language, file-tree, source filtering, and file-size limits
- Gemini-generated project summaries, code reviews, architecture data, recommendations, and interview questions
- Persistent PostgreSQL report, chat, repository, and user data
- Persistent ChromaDB code embeddings with repository-specific collections
- Repository-grounded RAG chat with file and line references
- Analysis history, report deletion, re-analysis, chat sessions, and interview question review
- Responsive React/Tailwind interface with protected routes and loading/error/empty states

## Architecture

```mermaid
flowchart LR
    Browser[React + Vite] -->|REST / JWT| Nginx[Nginx]
    Nginx -->|/api| Backend[Spring Boot]
    Backend --> Postgres[(PostgreSQL)]
    Backend -->|HTTP| Chroma[(ChromaDB)]
    Backend -->|REST| Gemini[Google Gemini]
    Backend -->|REST| GitHub[GitHub API]
```

## Technology Stack

| Area | Technology |
|---|---|
| Frontend | React 18, Vite, Tailwind CSS, React Router, Axios |
| Backend | Java 17, Spring Boot 3, Spring Security, Spring Data JPA |
| Authentication | JWT and BCrypt |
| Database | PostgreSQL |
| Vector search | ChromaDB |
| AI | Google Gemini generation and embeddings |
| External source | GitHub REST API |
| Deployment | Docker and Docker Compose |

## RAG Pipeline

1. Parse and validate the GitHub URL.
2. Retrieve repository metadata and the recursive file tree.
3. Filter excluded directories and unsupported or oversized files.
4. Chunk source code while preserving file path and start/end line metadata.
5. Generate Gemini embeddings for every chunk.
6. Assign a monotonically increasing database-backed analysis generation. Tag a versioned replacement collection with that generation, populate and verify it, then activate it under a repository row lock only if it is still the latest generation.
7. Remove the previous collection only after activation succeeds.
8. Set repository indexing status to `READY`, `FAILED`, `INDEXING`, or `REINDEX_REQUIRED`.
9. Retrieve repository-specific chunks for chat questions.
10. Generate the answer with retrieved code context and explicit file/line references.

Gemini generation uses `gemini-4-neon` by default. Embeddings use
`gemini-embedding-2` with 768 output dimensions. Generation and embedding
models may be overridden with `GEMINI_GENERATION_MODEL`,
`GEMINI_EMBEDDING_MODEL`, and `GEMINI_EMBEDDING_DIMENSIONS`.

Code chunks are formatted as `title: {file path} | text: {code chunk}`.
Queries use `task: code retrieval | query: {user question}`. The active
collection name and its embedding model/dimension are persisted per repository.
Generation updates and index activation use PostgreSQL row-level pessimistic
locking, so stale analysis runs cannot replace a newer active index.
If the active index is missing or incompatible, chat returns `REINDEX_REQUIRED`
and asks the user to analyze the repository again. Failed replacement indexing
retains the previous active collection and its metadata.

Chat sessions cannot be created until a compatible active index is available.

## Local Setup

### Prerequisites

- Java 17+
- Maven (or the included Maven wrapper)
- Node.js 18+
- PostgreSQL 15+ (unless using Docker)
- ChromaDB (unless using Docker)

### Environment

Copy `.env.example` to `.env`. Never commit real credentials.

Required for Docker:

```text
JWT_SECRET=<base64-encoded secret of at least 32 bytes>
```

Optional integrations:

```text
GEMINI_API_KEY=<Google Gemini API key>
GITHUB_TOKEN=<GitHub PAT for private or higher-rate-limit access>
GEMINI_GENERATION_MODEL=gemini-4-neon
GEMINI_EMBEDDING_MODEL=gemini-embedding-2
GEMINI_EMBEDDING_DIMENSIONS=768
```

Generate a JWT secret locally:

```bash
openssl rand -base64 48
```

### Run Locally

Start PostgreSQL and ChromaDB with Docker or run them locally, then:

```bash
cd backend
./mvnw spring-boot:run
```

In another terminal:

```bash
cd frontend
npm ci
npm run dev
```

The frontend runs on `http://localhost:5173` and proxies `/api` to port `8080`.

### Run with Docker Compose

```bash
cp .env.example .env
# Edit .env and set secure values
docker compose up --build
```

Frontend: `http://localhost:5173`
Backend: `http://localhost:8080`

Docker validation in the current development host requires a Docker CLI.

## API Overview

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/auth/register` | Register a user |
| POST | `/api/auth/login` | Authenticate and receive JWT |
| POST | `/api/analysis` | Analyze a repository |
| GET | `/api/analysis/history` | List the current user's reports |
| GET | `/api/analysis/{id}` | Open an owned report |
| DELETE | `/api/analysis/{id}` | Delete an owned report |
| POST | `/api/chat/sessions` | Create a repository chat |
| GET | `/api/chat/sessions` | List owned chat sessions |
| GET | `/api/chat/sessions/{id}/messages` | Read owned conversation messages |
| POST | `/api/chat/sessions/{id}/messages` | Send an owned RAG chat message |
| GET | `/api/questions/repository/{repositoryId}` | Read owned repository interview questions |
| GET | `/api/settings` | Read credential configuration status |
| POST | `/api/settings` | Update runtime credential configuration |

All endpoints except `/api/auth/**` require a valid bearer JWT.

## Testing

Run the backend unit tests:

```bash
cd backend
./mvnw test
```

The backend test suite includes coverage for:

- Controller authorization and settings: `AnalysisControllerAuthorizationTest`, `ChatControllerAuthorizationTest`, and `SettingsControllerTest`.
- JWT handling: `JwtTokenProviderTest`.
- Chat, code chunking, Gemini integration, and GitHub service behavior: `ChatServiceTest`, `CodeChunkerTest`, `GeminiServiceTest`, and `GitHubServiceTest`.
- Repository indexing coordination and vector-store behavior: `RepositoryIndexCoordinatorTest` and `VectorStoreServiceTest`.

Build the frontend for production:

```bash
cd frontend
npm run build
```

## Security Notes

- Passwords are stored with BCrypt.
- API responses do not return passwords or complete credential values.
- JWT credentials must be supplied through `JWT_SECRET`; no committed application fallback secret is used.
- GitHub and Gemini credentials must be supplied through environment variables. Browser credential overrides are disabled.
- Report, chat, and question endpoints enforce user ownership.
- GitHub and repository file inputs are size/directory/extension filtered.
- Stack traces and credential values are not returned to API clients.

## Known Limitations

- Gemini and GitHub network integrations require valid external credentials.
- ChromaDB is configured as the required persistent vector store and is not a prototype-only fallback.
- Re-analysis executes repository fetching and Gemini analysis synchronously.
- External API availability, quotas, and rate limits remain service-provider conditions.
- Live Gemini and GitHub network calls require valid credentials and are not automatically exercised by unit tests.
