# Contributing to xcout-agent

Thanks for your interest! xcout-agent is the Spring Boot starter that discovers microservice topology.

## Prerequisites

- Java 21+
- Maven 3.9+

## Build

```bash
mvn verify
```

No external services needed — the agent is a pure library with no runtime dependencies on Neo4j or xcout-server.

## Opening a PR

- One concern per PR — bug fixes, features, and refactors in separate PRs.
- Describe the *why* in the PR body; the diff shows the *what*.
- Run `mvn verify` locally before requesting review.

## Code style

- Java 21 — use records, pattern matching, text blocks freely.
- No Lombok.
- Minimal comments — reserve them for non-obvious decisions.

## Reporting issues

Open an issue on [GitHub](../../issues) with: a description, steps to reproduce, Java + Maven version, and any relevant stack traces.

## License

By contributing, you agree your contributions are licensed under Apache 2.0.
