# Spec Parsing Patterns

Use this reference when converting protocol prose, RFC-style text, pseudocode,
or implementation notes into a message-flow diagram.

## Extract

- Participants and their trust roles.
- Long-term keys, ephemeral keys, prekeys, signatures, nonces, counters, and
  transcript hashes.
- Message order, optional branches, retries, and failure exits.
- Authentication claims per message.
- Confidentiality and integrity assumptions.

## Normalize

- Name actors by role, not by implementation class.
- Keep cryptographic material explicit: `IK_A`, `SPK_B`, `OPK_B`, `EK_A`.
- Mark generated values with `generate`.
- Mark derived secrets with `derive`.
- Mark encrypted payloads as `AEAD(key, aad, plaintext)`.

## Verify

- Every key used in a message is introduced earlier or defined as long-term
  state.
- Every signature names the signing key and signed transcript.
- Every decryption has a matching encryption context.
- Optional paths are labeled with their condition.
