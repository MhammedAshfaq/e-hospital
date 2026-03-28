# Claude Code Setup for E-Hospital Project

## Overview

This document explains how Claude Code is configured for the e-hospital multi-tenant hospital management SaaS platform.

---

## The 5-Part Architecture

### 1. **CLAUDE.md — The Brain** 🧠
**Location:** `/Users/apple/Desktop/Java/e-hospital/CLAUDE.md`

**Purpose:** Single source of truth for Claude about this project
- Build commands (Maven)
- Service startup order
- Module structure & naming conventions
- Architecture rules & constraints
- Key file locations
- Environment variables needed

**Who Reads It:** Claude automatically loads this on every session start

**What It Contains:**
```
✅ ./mvnw clean install (how to build)
✅ Service startup order (config-server → registry → gateway → auth → user → notification)
✅ Module structure (pom.xml, docker/, each service folder)
✅ Database naming (auth_20260222113224__table_set_up.sql)
✅ API convention (/api/v1/{service-name}/{resource})
✅ Key rules (no direct service-to-service HTTP, JWT stateless, Flyway manages DB)
```

---

### 2. **/skills — Reusable Workflows** 🔧
**Location:** `.claude/skills/`

**Purpose:** Custom commands that extend Claude Code's capabilities

**Built-in Skills:**
- `/commit` — Create a git commit
- `/review-pr` — Review a pull request
- `/simplify` — Refactor & optimize code
- `/loop` — Run commands on intervals
- `/schedule` — Schedule remote agents

**Custom Skills You Can Add:**
Create markdown files with frontmatter to define workflows:

```markdown
---
name: build-validate
description: Validate that all modules build without errors
---

# Build Validation Workflow

Steps:
1. Run ./mvnw clean package -DskipTests
2. Check for compilation errors
3. Report results
```

Then invoke it: `/build-validate`

**Examples to Create:**
- `test-suite.md` — Run all tests
- `docker-setup.md` — Start Docker infrastructure
- `service-startup.md` — Start services in correct order
- `db-migrate.md` — Run Flyway migrations
- `api-test.md` — Test API endpoints

---

### 3. **/hooks — Guardrails & Automation** 🛡️
**Location:** `.claude/hooks/README.md` (documentation) + `.claude/settings.json` (configuration)

**Purpose:** Automated actions that run at specific events without user intervention

**How They Work:**
```
User edits file
    ↓
Claude calls Edit tool
    ↓
PostToolUse hook fires
    ↓
Hook command runs (format code, validate, log)
    ↓
Result to user
```

**Current Hooks (Active):**

1. **PostToolUse → Write/Edit**
   - Validates file modifications
   - Checks Java, XML, YAML files
   - Prevents modifying build artifacts by mistake

2. **PostToolUse → Bash**
   - Logs Maven operations
   - Creates audit trail of `mvn` commands

**Recommended Hooks to Add:**
- Pre-build validation (check pom.xml syntax)
- Post-build testing (run tests after Maven builds)
- Code formatting (auto-format Java files)
- Git pre-push checks (verify main branch isn't broken)

**How to Configure:**
Edit `.claude/settings.json` → `hooks` section

---

### 4. **/docs — Architecture Decisions** 📚
**Location:** `.claude/docs/`

**Purpose:** Claude-specific documentation (separate from product docs in `/documents/`)

**Contains:**
- System architecture explanation
- Why certain choices were made
- Common tasks & how-tos
- Decision log
- Testing strategy
- Troubleshooting guide

**Quick Reference:**
```
E-Hospital Stack:
├── Java 21 + Spring Boot 4.0.3
├── Spring Cloud 2025.1.1 (Eureka, Config Server)
├── PostgreSQL 16 (shared DB, per-service migrations)
├── RabbitMQ (async messaging)
└── Docker Compose (local dev)

Service Startup Order:
1. config-server (8888) ← All others depend on this
2. service-registry (8761) ← Services register here
3. api-gateway (8080) ← Entry point for all API calls
4. auth-service (8081)
5. user-service (8082)
6. notification-service (8083)

Database:
├── Single DB: "ehospital"
├── Per-service schema (auth, user, notification tables)
├── Flyway manages migrations automatically
└── Naming: {service}_{timestamp}__{description}.sql
```

---

### 5. **/src — Actual Product Logic** 💻
**Location:** `/Users/apple/Desktop/Java/e-hospital/`

**Purpose:** The working codebase

**Structure:**
```
e-hospital/
├── pom.xml                          (parent POM)
├── config-server/                   (Config Server)
├── service-registry/                (Eureka Registry)
├── api-gateway/                     (WebFlux Gateway)
├── auth-service/                    (Authentication)
├── user-service/                    (User Management)
├── notification-service/            (Notifications)
├── docker/                          (Docker setup)
├── documents/                       (Product docs)
├── CLAUDE.md                        (← Project brain)
└── .claude/                         (← Claude Code config)
    ├── settings.json                (permissions, hooks, env)
    ├── settings.local.json          (local overrides)
    ├── skills/                      (custom workflows)
    ├── hooks/                       (automation docs)
    └── docs/                        (architecture guides)
```

---

## Permissions Configured

Claude has **full access** to develop this project:

| Tool | Permission | Use |
|------|-----------|-----|
| Read | Allow | Read any file |
| Write | Allow | Create new files |
| Edit | Allow | Modify existing files |
| Glob | Allow | Find files by pattern |
| Grep | Allow | Search file contents |
| Bash(mvn:*) | Allow | Build with Maven |
| Bash(git:*) | Allow | Git operations |
| Bash(ls/cat/find) | Allow | File exploration |
| Bash(java/docker) | Allow | Runtime management |

**Default mode:** `acceptEdits` — Claude can make code changes without asking

---

## Environment Setup

**Configured in `.claude/settings.json`:**

```json
{
  "env": {
    "JAVA_HOME": "/usr/libexec/java_home -v 21",
    "MAVEN_OPTS": "-Xmx1024m"
  },
  "model": "claude-haiku-4-5-20251001",
  "alwaysThinkingEnabled": true
}
```

**Manual Setup Before First Use:**

```bash
# Start Docker infrastructure
cd docker && docker compose up -d postgres rabbitmq

# Start services (in this order)
./mvnw clean install                              # Build all
./mvnw spring-boot:run -pl config-server         # 1. Config Server (8888)
./mvnw spring-boot:run -pl service-registry      # 2. Service Registry (8761)
./mvnw spring-boot:run -pl api-gateway           # 3. API Gateway (8080)
./mvnw spring-boot:run -pl auth-service          # 4. Auth Service (8081)
./mvnw spring-boot:run -pl user-service          # 5. User Service (8082)
./mvnw spring-boot:run -pl notification-service  # 6. Notification Service (8083)
```

---

## What Claude Can Do Now

### Immediate Capabilities

✅ **Build & Compile**
- `./mvnw clean install` → Build all modules
- `./mvnw clean package -DskipTests` → Package for Docker
- Detect compilation errors, suggest fixes

✅ **Code Development**
- Create new services (with full checklist)
- Add API endpoints
- Implement features
- Refactor code

✅ **Database Migrations**
- Create Flyway migrations (correct naming)
- Migrate schemas per service
- Manage database changes

✅ **Git Workflow**
- Commit code (with auto-generated messages)
- Push branches
- Create pull requests
- Review code

✅ **Testing**
- Run unit tests
- Run integration tests
- Create new test cases

✅ **Troubleshooting**
- Debug failing builds
- Find bugs
- Suggest optimizations

### Advanced Capabilities (Unlocked)

🔄 **Automation**
- Pre/post-build hooks
- Auto-formatting
- Linting & validation
- Test runners

🎯 **Skills**
- Create custom workflows
- Reusable task templates
- Project-specific commands

📋 **Documentation**
- Auto-generate API docs
- Update architecture guides
- Maintain decision logs

---

## Quick Start Checklist

- [ ] **Read CLAUDE.md** (project rules & setup)
- [ ] **Start Docker:** `cd docker && docker compose up -d`
- [ ] **Build:** `./mvnw clean install`
- [ ] **Verify setup:** `./mvnw spring-boot:run -pl config-server`
- [ ] **Test Swagger UI:** Visit `http://localhost:8080/swagger-ui.html`
- [ ] **Ask Claude:** "Show me the project structure" or "How do I add a new endpoint?"

---

## File Hierarchy Summary

```
project/
├── CLAUDE.md ⭐                     ← READ THIS FIRST (project brain)
├── documents/                       ← Product architecture & design
├── .claude/ ⭐                      ← Claude Code configuration
│   ├── settings.json               ← Permissions, hooks, environment
│   ├── settings.local.json         ← Local overrides (gitignored)
│   ├── skills/                     ← Custom workflows (create as needed)
│   ├── hooks/                      ← Automation documentation
│   ├── docs/                       ← Architecture decisions & guides
│   └── SETUP.md ⭐                 ← This file
├── src/ (via pom.xml)              ← Actual code (6 services)
├── docker/                         ← Docker Compose setup
└── ... (other files)
```

---

## How to Use This Setup

### For Claude Code Sessions

1. **Start a session** in the e-hospital directory
2. **Claude reads CLAUDE.md automatically** (brain context loaded)
3. **Ask Claude to help:**
   ```
   "Build the auth-service and show me any errors"
   "Add a new endpoint to user-service: GET /api/v1/user/{id}"
   "Run the test suite and report failures"
   "Create a migration to add a new column to the users table"
   ```

### For Custom Workflows

4. **Create skills** in `.claude/skills/` as needed
5. **Configure hooks** in `.claude/settings.json` for automation
6. **Reference `.claude/docs/`** for decision-making context

### For Team Collaboration

7. **Commit `.claude/settings.json`** (shared permissions & hooks)
8. **Commit `.claude/docs/`** (shared architecture decisions)
9. **Ignore `.claude/settings.local.json`** (personal overrides)
10. **Add to `.gitignore`:**
    ```
    .claude/settings.local.json
    ```

---

## Troubleshooting

**"Config Server won't start"**
- Check port 8888 is free: `lsof -i :8888`
- Verify `CONFIG_GIT_URI` is set and accessible
- See CLAUDE.md for env vars

**"Services won't register with Eureka"**
- Ensure service-registry is running on 8761
- Check logs: `spring-boot:run` output
- Verify `spring.application.name` is set in application.yml

**"Database migrations not running"**
- Check Flyway history table: `flyway_schema_history_{service}`
- Verify migration file naming: `{service}_{timestamp}__{description}.sql`
- Review `.claude/docs/README.md` for naming conventions

**"Claude doesn't know about the project"**
- Restart the session to reload CLAUDE.md
- Verify `.claude/settings.json` is valid JSON
- Check Claude's context window (very large projects might exceed limits)

---

## Next Steps

1. **Open CLAUDE.md** and read the full project rules
2. **Explore documents/** for architecture diagrams
3. **Try a build:** Ask Claude "Build the entire project and report any errors"
4. **Create a skill:** Add a custom workflow in `.claude/skills/`
5. **Add hooks:** Configure automation in `.claude/settings.json`

---

## Key Contacts & Resources

| Resource | Purpose | Location |
|----------|---------|----------|
| **CLAUDE.md** | Project rules & setup | Project root |
| **documents/** | Architecture & design | Project root |
| **.claude/docs/** | Claude-specific guides | `.claude/docs/` |
| **API Docs** | Swagger/OpenAPI | `http://localhost:8080/swagger-ui.html` |
| **Service Registry** | Eureka Dashboard | `http://localhost:8761` |
| **Database** | pgAdmin | `http://localhost:5050` |

---

**Last Updated:** 2026-03-28
**Claude Model:** haiku-4-5-20251001 (thinking enabled)
**Status:** ✅ Full setup complete, ready for development
