<p align="center">
  <img src="docs/assets/logo.png" alt="OrbitDev+ Logo" width="280" />
</p>

<h1 align="center">OrbitDev+</h1>

<p align="center">
  <strong><em>From Idea to Production, Autonomously.</em></strong>
</p>

<p align="center">
  AI-powered platform that transforms a plain-language product description into production-ready, deployed, and monitored software — end to end.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Java-21-orange?style=flat-square&logo=openjdk" alt="Java 21" />
  <img src="https://img.shields.io/badge/Spring%20Boot-3.4-green?style=flat-square&logo=springboot" alt="Spring Boot" />
  <img src="https://img.shields.io/badge/React-18-blue?style=flat-square&logo=react" alt="React" />
  <img src="https://img.shields.io/badge/PostgreSQL-16-blue?style=flat-square&logo=postgresql" alt="PostgreSQL" />
  <img src="https://img.shields.io/badge/Claude%20API-Anthropic-blueviolet?style=flat-square" alt="Claude API" />
  <img src="https://img.shields.io/badge/Docker-Compose-2496ED?style=flat-square&logo=docker" alt="Docker" />
</p>

---

## What Is OrbitDev+?

OrbitDev+ orchestrates a fleet of **role-specialized AI agents** across **eight sequential phases** to take a product idea from a plain-English description all the way to deployed, monitored production code — with a human in control at every critical checkpoint.

Each phase is powered by purpose-built agents: some extract and structure requirements, some generate architecture decisions, some write production code, some review it, some write tests, and some handle deployment. Nothing advances without human approval. Everything is stored, versioned, and resumable.

### The Eight Phases

```
 IDEA                                                              PRODUCTION
  |                                                                     |
  v                                                                     v
 [1. Requirements] --> [2. Sprint Plan] --> [3. Architecture] --> [4. Dev Plan]
                                                                        |
                                                                        v
 [8. Monitoring] <-- [7. Deployment] <-- [6. Development] <-- [5. Export & Integrate]
```

| # | Phase | What Happens |
|---|-------|-------------|
| 1 | **Requirements Extraction** | AI agents process uploaded documents into structured, categorized, versioned requirements |
| 2 | **Sprint Plan Generation** | Decomposes requirements into Epics, Stories, and Tasks with estimates and dependencies |
| 3 | **Architecture Decisions** | Generates formal ADRs with options, tradeoffs, and justified recommendations |
| 4 | **Dev Plan** | Builds a dependency graph, resolves cross-epic dependencies, produces a strictly sequential execution queue |
| 5 | **Export & Integrate** | Export backlog, ADRs, and plans as JSON, CSV, Markdown, or PDF |
| 6 | **Development** | 9-agent pipeline per ticket: analyze, implement, review, test, fix bugs, commit, push, create PR, review PR |
| 7 | **Deployment** | Launch to production |
| 8 | **Monitoring** | Live production monitoring |

---

## Role-Specialized AI Agents

Every agent has a single responsibility. No agent does everything — each is purpose-built for its role:

| Agent | Role | Responsibility |
|-------|------|---------------|
| Requirements Extractor | Data Extraction | Processes raw documents into structured requirements |
| Sprint Planner | Planning | Decomposes requirements into engineering work items |
| ADR Generator | Architecture | Evaluates options and produces architecture decisions |
| Dev Planner | Sequencing | Builds dependency graphs and execution queues |
| Ticket Analyst | Analysis | Reads a ticket and produces a detailed implementation plan |
| Implementation Agent | Code Generation | Writes production-quality code from the plan |
| Pre-Push Reviewer | Code Review | Reviews code for correctness before push |
| Unit Test Agent | Test Generation | Generates comprehensive unit tests |
| E2E / Regression Agent | Test Generation | Generates integration and regression tests |
| Final Review Agent | Code Review | Full quality review — triggers bug fix if needed |
| Bug Fix Agent | Bug Fixing | On-demand diagnosis and fix, returns control to caller |
| Commit Agent | Simple Task | Generates precise, traceable commit messages |
| Push & PR Agent | Git Operations | Branches, pushes, and opens pull requests |
| PR Review Agent | Code Review | Final PR review — approves or sends back for rework |

---

## Smart Cache-Aware Session Management

OrbitDev+ is engineered for **cost efficiency without sacrificing quality**.

Anthropic's prompt cache has a **5-minute window** — cached tokens cost 90% less. OrbitDev+ exploits this aggressively:

- **All static context is cached**: system prompts, structured requirements, confirmed backlogs, ADRs
- **Cache timing is monitored**: the platform tracks the cache clock per session
- **Checkpoint before expiration**: at ~4 minutes, results are checkpointed to the database
- **Seamless session handoff**: a new cached session opens with full project context, resuming from the exact last checkpoint
- **Long workflows stay cheap**: even multi-hour pipelines with dozens of agent calls maintain cache efficiency

**Result**: up to **90% reduction** in Claude API costs compared to naive API usage, while maintaining full context continuity across sessions.

---

## Architecture

```
Browser (localhost:3000)
    |
    v
Frontend (React + TypeScript + Vite + Tailwind + Zustand)
    |
    v
Backend (Java 21 + Spring Boot 3.4)
    |
    |---> Claude API (Anthropic) --- AI agents
    |---> GitHub API -------------- Git operations, PRs
    |
    v
PostgreSQL 16 (Flyway-managed schema, 14 migrations)
```

### Tech Stack

| Layer | Technology |
|-------|-----------|
| **Backend** | Java 21 + Spring Boot 3.4 (Virtual Threads) |
| **AI Agents** | Claude API (Anthropic) — prompt caching, structured output, role-based model selection |
| **Frontend** | React 18 + TypeScript + Vite + Tailwind CSS + Zustand |
| **Database** | PostgreSQL 16 + Flyway migrations |
| **Testing** | JUnit 5 + Testcontainers (real PostgreSQL) + Vitest |
| **Infrastructure** | Docker Compose |
| **Git Integration** | GitHub API — branch, commit, push, PR, merge (all autonomous) |

### Key Technical Decisions

- **BYOK (Bring Your Own Key)** — users provide their own Anthropic API key; encrypted with AES-256-GCM at rest
- **Prompt caching** — all agent calls use Anthropic's cache for static content; cache-aware session management for long workflows
- **Per-project model configuration** — choose Haiku (fast/cheap), Sonnet (balanced), or Opus (highest quality) per work type
- **No auth for MVP** — single-user, project-scoped architecture; designed for clean multi-user upgrade path
- **Testcontainers** — real PostgreSQL in tests, no H2 divergence bugs
- **Human-in-the-loop** — AI proposes, human decides; no phase advances without explicit confirmation

---

## Project Structure

```
OrbitDevPlus/
|-- backend/                 # Java 21 + Spring Boot API server
|   |-- src/main/java/com/orbitdev/
|   |   |-- config/          # Security, CORS, Claude, Async configs
|   |   |-- feature/         # Business features (sprint, adr, planner, devagent)
|   |   |-- shared/          # Shared domain (project, ticket, review, agent, apikey, requirements)
|   |-- src/main/resources/
|       |-- db/migration/    # Flyway SQL migrations (V001-V014)
|
|-- frontend/                # React + TypeScript + Vite
|   |-- src/
|       |-- api/             # API client layer (Axios)
|       |-- components/      # Reusable UI components
|       |-- pages/           # Route pages (Dashboard, Sprint, ADR, Planner, etc.)
|       |-- stores/          # Zustand state management
|       |-- types/           # TypeScript type definitions
|
|-- database/                # SQL migrations (source of truth)
|-- docs/                    # Planning, guides, and development docs
|-- demo-recorder/           # Playwright-based demo video recording
|-- docker-compose.yml       # Full stack: PostgreSQL + Backend + Frontend
```

---

## Getting Started

### Prerequisites

| Tool | Version |
|------|---------|
| Java (JDK) | 21+ |
| Node.js | 18+ |
| Docker & Docker Compose | 24+ |

### Quick Start

```bash
# 1. Clone
git clone https://github.com/<your-username>/OrbitDevPlus.git
cd OrbitDevPlus

# 2. Environment
cp .env.example .env
# Edit .env and set: ORBITDEV_ENCRYPTION_KEY (generate with: openssl rand -base64 32)

# 3. Run everything
docker compose up --build
```

| Service | URL |
|---------|-----|
| Frontend | http://localhost:3000 |
| Backend API | http://localhost:8080 |
| PostgreSQL | localhost:5432 |

### Development Mode (Hot-Reload)

```bash
# Terminal 1 — Database
docker compose up db

# Terminal 2 — Backend
./gradlew bootRun

# Terminal 3 — Frontend
cd frontend && npm install && npm run dev
```

### First Run

1. Open http://localhost:3000
2. Go to **Settings** and connect your Claude API key (get one at [console.anthropic.com](https://console.anthropic.com))
3. Create a new project with a product description or upload spec documents
4. Walk through the phases: Requirements -> Sprint Plan -> Architecture -> Dev Plan

---

## Database Schema

14 Flyway-managed migrations covering:

- **Core**: `project`, `project_file`, `ticket`, `ticket_dependency`
- **Sprint Planning**: `sprint_plan`, `epic`, `story`, `task`
- **Architecture**: `adr`, `adr_option`
- **Dev Planning**: `dev_plan`, `ticket_order`, `dependency_edge`
- **Development**: `agent_run`, `pipeline_result`, `github_connection`
- **Platform**: `review_session`, `api_key`, `agent_model_config`
- **Requirements**: `project_requirement_version`, `project_requirement`

---

## Development Status

| Phase | Status |
|-------|--------|
| Requirements Extraction | Done |
| Sprint Plan Generation | Done |
| Architecture Decisions | Done |
| Dev Plan | Done |
| Export & Integrate | Planned |
| Development (9-Agent Pipeline) | In Progress |
| Deployment | Planned |
| Monitoring | Planned |

---

## License & Legal Notice

**All Rights Reserved.**

This project is the exclusive intellectual property of **Mohammad Abid**. No part of this software, including but not limited to source code, documentation, design, architecture, prompts, and configurations, may be copied, modified, distributed, used, reproduced, or incorporated into any other project — whether for commercial, educational, personal, or any other purpose — without prior **explicit written permission** from the author.

Viewing this repository does not grant any rights to use, fork, clone, or replicate any part of it. Unauthorized use of this project or any of its components may result in legal action.

For licensing inquiries or permission requests, contact the author directly.

See [LICENSE](./LICENSE) for full terms.

---

<p align="center">
  <strong>OrbitDev+</strong> — <em>From Idea to Production, Autonomously.</em>
</p>
