# ASCII Sequence Diagram

Use ASCII diagrams when Mermaid is not appropriate for the target document.

```text
Device A                 Relay                 Device B
   |                       |                       |
   | encrypted envelope    |                       |
   |---------------------->|                       |
   |                       | encrypted envelope    |
   |                       |---------------------->|
   |                       | encrypted receipt     |
   |<----------------------------------------------|
```

## Rules

- Keep columns aligned.
- Use role names, not implementation classes.
- Label each message with its security property.
- Add a short legend for key names and trust boundaries.
