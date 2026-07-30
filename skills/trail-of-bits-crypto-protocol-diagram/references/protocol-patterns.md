# Protocol Patterns

Use these patterns as starting points for protocol diagrams.

## Key Agreement

```text
A -> B: identity key, ephemeral key, prekey reference
B -> A: identity key, ephemeral key, signature, optional one-time prekey
A, B: derive shared secret from DH outputs and transcript
```

## Double Ratchet Message

```text
Sender: advance sending chain
Sender -> Recipient: header, nonce, ciphertext, authentication tag
Recipient: select or create receiving chain, decrypt, advance chain
```

## Store And Forward

```text
Sender -> Relay: encrypted envelope
Relay: persist before forwarding
Relay -> Recipient: unchanged encrypted envelope
Recipient -> Sender: delivery receipt as a separate encrypted envelope
```

## Trust Boundary Labels

- `trusted endpoint`: owns identity/session keys.
- `untrusted relay`: sees metadata only.
- `transport peer`: provides link connectivity, not application trust.
