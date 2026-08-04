# ADR-0011: Versioned offline route scorer weights

## Status

Accepted — 2026-08-04

Updates ADR-0007 without introducing LLM, cloud, runtime training or internet
dependency.

## Context

ADR-0007 introduced rule-based Mesh AI as an internal dispatcher. The next
increment needs a small offline route scorer that is more explicit and tunable
than hardcoded Kotlin coefficients, while preserving deterministic behaviour,
testability and privacy boundaries.

The scorer must remain suitable for a debug APK and field stand:

- no LLM;
- no model download;
- no runtime training;
- no server or internet dependency;
- no plaintext payload input;
- no full peer graph exposure in logs/UI.

## Decision drivers

- make routing/link-quality weights versioned and auditable;
- keep the scorer tiny enough for APK packaging;
- avoid TensorFlow Lite or other heavy runtime dependencies for a simple linear
  model;
- keep route decisions deterministic and unit-testable;
- allow later offline retraining/calibration after physical-device evidence.

## Considered options

1. **Keep hardcoded weighted sum only.** Simple, but weights are not a separate
   artifact and cannot be audited/versioned cleanly.
2. **TensorFlow Lite model.** Useful for larger classifiers, but unnecessary
   dependency and binary complexity for the current feature set.
3. **Versioned JSON logistic-regression weights.** Small, transparent,
   deterministic and easy to test. Accepted.
4. **LLM assistant.** Rejected for this layer; routing needs numeric,
   predictable decisions.

## Decision

Package `mesh_route_scorer_v1.json` inside the Android APK assets:

- model type: `logistic_regression`;
- inputs: connected, trusted, freshness, delivery success rate, failure rate,
  battery placeholder and traffic priority;
- output: score percent used by fallback route ranking and Mesh Intelligence
  predictions;
- privacy flags must declare no plaintext payload, no full device graph and no
  internet requirement;
- runtime validates version/type/privacy flags/finite weights;
- if asset loading fails, runtime falls back to the built-in default weights
  compiled from the same JSON contract;
- UI may show the model version, but not weights, full peer IDs or full graph.

This does not supersede shortest-path logic:

1. direct known endpoint still wins;
2. known topology shortest next-hop still wins;
3. weighted route scorer ranks only the fallback candidates and link
   intelligence recommendations.

## Consequences and risks

Positive:

- scorer weights are traceable and reviewable;
- APK remains fully offline;
- no additional native/ML dependency is introduced;
- tests can validate parsing, privacy flags and ranking behaviour.

Risks:

- v1 weights are heuristic, not field-trained;
- predicted delivery is an estimate, not a guarantee;
- physical route-quality evidence is still required before production claims;
- future trained weights must be versioned and revalidated against privacy and
  safety constraints.

## Verification

- parser accepts only supported version/type and safe privacy flags;
- stable connected trusted link outranks stale/failing link;
- command/control priority remains deterministic;
- critical links cannot show high delivery prediction;
- build evidence confirms the JSON asset is packaged in the APK.

## Links

- ADR-0004
- ADR-0007
- `FR-MESHAI-01`
- `FR-MESHINTEL-01`
- `AC-12`
