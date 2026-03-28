# Claude Hooks — Guardrails & Automation

This directory documents the automation hooks configured in `.claude/settings.json`.

## What Are Hooks?

Hooks are automated commands that run at specific points in the Claude Code lifecycle. They enforce guardrails, validate changes, and automate repetitive tasks **without explicit user invocation**.

## Hook Events

| Event | Trigger | Use Case |
|-------|---------|----------|
| **PreToolUse** | Before a tool executes | Validate inputs, add pre-conditions |
| **PostToolUse** | After a tool succeeds | Run tests, format code, lint |
| **PostToolUseFailure** | After a tool fails | Cleanup, log errors, retry strategies |
| **SessionStart** | When Claude starts | Load environment, print startup messages |
| **Stop** | When Claude stops | Cleanup resources, archive logs |

## E-Hospital Project Hooks

### Current Hooks (from settings.json)

#### 1. **PostToolUse → Write/Edit**
- **Purpose:** Validate file modifications
- **Action:** Echoes confirmation message for Java, XML, YAML files
- **Why:** Ensures we're modifying the right files (not test artifacts or build outputs)

#### 2. **PostToolUse → Bash**
- **Purpose:** Log Maven operations
- **Action:** Detects and logs `mvn` or `./mvnw` commands
- **Why:** Creates an audit trail of build commands executed

## Recommended Additional Hooks

These hooks are described but NOT yet configured. Add them to `.claude/settings.json` if desired:

### Pre-Build Validation
```json
{
  "event": "PreToolUse",
  "matcher": "Bash(mvn:*)",
  "action": "Check pom.xml syntax, verify Maven is installed"
}
```

### Post-Build Testing
```json
{
  "event": "PostToolUse",
  "matcher": "Bash(mvn:*)",
  "action": "Run tests if pom.xml changed, fail if tests don't pass"
}
```

### Code Format Enforcement
```json
{
  "event": "PostToolUse",
  "matcher": "Write|Edit",
  "action": "Auto-format Java files (checkstyle, spotbugs)"
}
```

### Git Pre-Push Check
```json
{
  "event": "PreToolUse",
  "matcher": "Bash(git push:*)",
  "action": "Verify main branch is not broken, all tests pass"
}
```

## How to Add/Edit Hooks

1. Open `.claude/settings.json`
2. Edit the `hooks` section
3. Save and reload (`/hooks` menu)

All hooks must be valid JSON and follow the schema in settings.json.

## Hook Execution Flow

```
User Action
    ↓
PreToolUse Hook (if configured)
    ↓
Tool Executes
    ↓
PostToolUse Hook (if configured & tool succeeded)
    ↓
Result to User
```

## Best Practices

- ✅ Keep hooks **fast** (< 5 seconds)
- ✅ Make hooks **non-blocking** (use `async: true` if slow)
- ✅ Log failures clearly (hook errors are shown in UI)
- ✅ Test hooks manually before deployment
- ❌ Don't use hooks to replace permissions (use `.claude/settings.json` `allow/deny` instead)
- ❌ Don't use hooks for interactive prompts (they run headless)

## Testing Hooks

To test a hook manually:

```bash
# Simulate a PostToolUse hook on Write
echo '{"tool_name":"Write","tool_input":{"file_path":"auth-service/pom.xml"}}' | \
  bash -c 'jq -r ".tool_input.file_path"'

# Should output: auth-service/pom.xml
```

## Debugging

If hooks aren't running:
1. Check `.claude/settings.json` syntax: `jq . .claude/settings.json`
2. Verify the matcher pattern matches your tool call
3. Check Claude Code logs: `~/.claude/logs/`
4. Reload hooks: `/hooks` menu → "Reload"
