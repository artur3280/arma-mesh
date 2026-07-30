# Improvements for `network-engineer`

Generated: 2026-05-27
Scope: additive project hardening for the copied Agent Skills Hub skill. This file does not replace `SKILL.md`; use it as a local improvement checklist before relying on the skill in project work.

## Purpose

Expert network engineer specializing in modern cloud networking,

## Classification

- Categories: security-sensitive, time/source-sensitive, external-system, data-contract
- Original source: `agent-skills-hub-main/skills/network-engineer`
- Project copy: `SKILS/network-engineer`

## Resource Map

- Отдельные resource-директории не найдены; перед использованием опираться на `SKILL.md` и добавлять examples/evals при первом повторяемом сценарии.

## Improvements To Apply

- Уточнить frontmatter `description`: добавить явные триггеры, допустимые входы, ожидаемый результат и границы применения.
- Добавить хотя бы минимальные examples/evals или checklist, чтобы использование скила было проверяемым и воспроизводимым.
- Добавить простой validator или self-check checklist, если скил принимает решения, генерирует код или меняет файлы.
- Усилить authorization gate: работать только в явно разрешенном окружении, не помогать с несанкционированным доступом, фиксировать scope и доказательства разрешения.
- Указать source-of-truth и правило актуализации: проверять свежие данные/документацию перед рекомендациями, которые могут измениться со временем.
- Добавить environment isolation: не смешивать credentials, base URLs, workspaces, tenants и tokens между окружениями.
- Уточнить правила работы с данными: schema/source validation, sample-size limits, privacy constraints и проверку формата до преобразований.
- Добавить 2-3 реалистичных eval prompt с ожидаемыми артефактами, чтобы можно было сравнивать качество изменений скила.

## Pre-Use Verification Checklist

- [ ] Подтвердить, что задача действительно попадает под triggers из `SKILL.md`.
- [ ] Подтвердить явное разрешение, scope и легальность security-действий до любых инструкций или команд.
- [ ] Проверить актуальные источники перед датозависимыми, финансовыми, медицинскими, legal/compliance или ranking-рекомендациями.
- [ ] Проверить окружение, tenant/workspace, credentials и base URL до внешних операций.
- [ ] Найти authoritative source для контрактов, payloads, workflow и expected output перед изменениями.
- [ ] Не расширять acceptance criteria и не ослаблять проверки без явного проектного правила.
- [ ] После применения скила записать, что изменено, почему и чем проверено.

## Documentation Requirement

When this skill materially affects code, tests, payloads, security analysis, external systems, or user-facing artifacts, record the decision, changed files, verification commands, and remaining risks in the project-defined documentation flow.
