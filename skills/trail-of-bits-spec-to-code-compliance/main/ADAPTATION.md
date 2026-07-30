# Codex Adaptation: trail-of-bits-spec-to-code-compliance

- Adapted: 2026-05-27
- Source: https://skills-hub.ai/skills/trail-of-bits-spec-to-code-compliance
- Original snapshot: `skills-hub-ai-snapshot-2026-05-27/skills/trail-of-bits-spec-to-code-compliance`
- Project conflict: no
- Platforms: `CLAUDE_CODE`
- Category: `build`
- Permissions: none declared
- Signed: yes
- Certified: yes
- Source verified: no
- Classification: `security-sensitive`, `time-source-sensitive`, `external-source`, `signed`, `certified`
- Original SHA-256: `be0d57819b986e562562bec11d45bcaa959d72a48f0c82a25aa1defb85b7f977`
- Adapted SHA-256: `3607bd4e85b8528f475e5bddf5e117665cb82127b01d6794f63e03ced392094c`

## Purpose

Verifies code implements exactly what documentation specifies for blockchain audits. Use when comparing code against whitepapers, finding gaps between specs and implementation, or performing compliance checks for protocol implementations.

## Adaptation Applied

- Added a Codex compatibility layer before the upstream instructions.
- Preserved the upstream instructions under `## Upstream Skill Instructions`.
- Added project-first source-of-truth, no-guessing, no-overwrite, verification, and traceability rules.
- Added conditional gates for security-sensitive, time-sensitive, external-system, and data-contract work where applicable.

## Import Guidance

This skill was copied from the `SKILS/trail-of-bits-spec-to-code-compliance` source catalog into the active `skills/trail-of-bits-spec-to-code-compliance` catalog after sampling and validation.

## Minimum Validation Before Use

- Confirm the skill trigger matches the user request.
- Confirm project source-of-truth artifacts for contracts, paths, commands, and environments.
- Run any task-relevant tests or checks before claiming completion.
- Record limitations if only a documentation-level adaptation has been validated.
