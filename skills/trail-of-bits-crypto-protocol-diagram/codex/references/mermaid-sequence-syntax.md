# Mermaid Sequence Syntax

Use `sequenceDiagram` for protocol diagrams.

```mermaid
sequenceDiagram
    participant A as Device A
    participant R as Relay
    participant B as Device B
    A->>R: encrypted envelope
    R->>B: encrypted envelope
    B-->>A: encrypted delivery receipt
```

## Conventions

- Use `->>` for messages.
- Use `-->>` for acknowledgements or receipts.
- Use `Note over A,B:` for shared derivation or transcript notes.
- Use `alt`, `else`, and `end` for conditional paths.
- Keep message labels short; put detailed cryptographic notes below the diagram.

## Required Notes

For cryptographic diagrams, add notes for:

- identity binding;
- signature coverage;
- key derivation inputs;
- replay or deduplication controls;
- what relays can and cannot observe.
