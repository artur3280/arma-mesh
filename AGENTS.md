# Project instructions

## Source of truth

1. Accepted records in `docs/adr/`.
2. Canonical specifications in `docs/canonical/`.
3. Root `README.md`.
4. Implementation and tests must either conform to the above or introduce an
   explicit ADR/spec update in the same change.

## Non-negotiable boundaries

- Preserve the product concept: decentralized tactical data network; chat is
  only the first capability.
- No central server, internet dependency, callsign-as-identity, plaintext
  payload relay, private-key export, or hidden acceptance-criteria weakening.
- Do not implement custom cryptographic primitives. Use audited library APIs and
  pin versions/checksums.
- Keep link peers, trusted contacts, application relays, and external IP routers
  as distinct concepts.
- Treat `targetSdk = latest` as a decision to resolve and pin at implementation
  kickoff, never as an unversioned build setting.

## Required change flow

1. Read `docs/canonical/README.md` and affected ADRs.
2. Link every material change to requirement and acceptance-criteria IDs.
3. Add or update tests at the affected layer.
4. Record deviations in `docs/canonical/09-open-decisions.md` or a new ADR.
5. Report exact verification commands and limits; never claim device or
   security verification from static documentation alone.

## Safety and privacy

- Never log plaintext messages, private keys, ratchet state, QR payloads, full
  device identifiers, or complete peer graphs.
- Test only on authorized devices and controlled radio environments.
- Security-sensitive changes require independent review before release.
