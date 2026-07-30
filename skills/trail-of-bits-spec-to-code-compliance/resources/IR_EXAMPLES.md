# IR Examples

## Example 1 Spec IR Record

```yaml
id: SPEC-001
source: docs/canonical/04-mesh-protocol.md
requirement: Relay must not decrypt payload ciphertext.
normative: MUST
```

## Example 2 Code IR Record

```yaml
id: CODE-001
source: app/src/main/java/.../RelayEngine.kt
behavior: Persists and forwards CipherText without plaintext access.
evidence: reviewed source or test output
```

## Example 3 Alignment Record Positive Case

```yaml
spec: SPEC-001
code: CODE-001
status: aligned
reason: Code forwards opaque ciphertext and has no decrypt dependency.
```

## Example 4 Divergence Finding Critical Issue

```yaml
spec: SPEC-001
code: CODE-002
status: divergent
severity: critical
reason: Relay logs plaintext before forwarding.
required_change: Remove plaintext access and add regression coverage.
```
