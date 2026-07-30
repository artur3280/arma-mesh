---
name: officialskills-openai-security-threat-model
description: "Repository-grounded threat modeling that enumerates trust boundaries, assets, attacker capabilities, abuse paths, and mitigations, and writes a concise Markdown threat model. Trigger only when the user explicitly asks to threat model a codebase or path, enu..."
---

# Officialskills Openai Security Threat Model

Use this Cursor AI adapted skill when the task matches the preserved source
skill and the current agent is Cursor.

## Cursor Configuration

- Provider: Cursor AI
- Model: auto
- Source: `../main/`
- Cursor rule: `.cursor/rules/skill.mdc`

## Workflow

1. Keep Cursor model selection on `auto`.
2. Read only the relevant source context from `../main/`.
3. Use provider-local `scripts/`, `references/`, `resources/`, and `assets/`
   first when they exist.
4. Follow project instructions, repository rules, and active Cursor rules before
   generic skill guidance.
5. Validate local changes before handoff.
6. Do not overwrite existing skills or mutate external systems unless the user
   explicitly requested that scope.

## Handoff

Report:

- provider: cursor
- model: auto
- source used:
- actions taken:
- validation:
- limitations:
