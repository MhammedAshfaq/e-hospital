# Claude Skills — Reusable Workflows

This directory contains custom workflows and commands that extend Claude Code's capabilities for the e-hospital project.

## What Are Skills?

Skills are reusable, composable workflows that you can invoke with `/skillname`. They encapsulate common patterns and automation for this specific project.

## E-Hospital Project Skills

### Standard Skills (Built-in)
- `/commit` — Create a git commit with Claude's analysis
- `/review-pr` — Review a pull request
- `/simplify` — Refactor and clean up code
- `/loop` — Run a command on recurring intervals
- `/schedule` — Create scheduled remote agents

### Project-Specific Skills (Custom)

You can create custom skills by adding files here. Examples:

- **build-validate.md** — Validate that all modules build without errors
- **test-suite.md** — Run the complete test suite (all modules)
- **docker-setup.md** — Start the Docker infrastructure (postgres, rabbitmq)
- **service-startup.md** — Start services in the correct order (config-server → registry → gateway → auth → user → notification)
- **db-migrate.md** — Run Flyway migrations for a specific service
- **api-test.md** — Test API endpoints via Swagger UI

## How to Create a Skill

A skill is a markdown file with a description block at the top:

```markdown
---
name: Your Skill Name
description: What this skill does (one line)
---

# Your Skill Description

Instructions for Claude on how to execute this workflow...
```

## Usage

To invoke a skill from the CLI or within Claude:

```
/skillname
```

To list all available skills:

```
/help skills
```
