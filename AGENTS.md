# Agent instructions

This repository is a sample backend that Redpact tests. Keep it small and
realistic: each feature exists to exercise a dependency, a transaction or a
load pattern that Redpact must handle.

- Write code, comments, docs and commit messages in English.
- Read every endpoint and credential from the environment. Never add
  defaults that point at a local service, and never add Testcontainers:
  Redpact provides the dependencies.
- Write the test first and see it fail. Prefer table-driven tests.
- Use braces for every control-flow body and return early.
- Run tests through Redpact when it is installed (`redpact test`), otherwise
  `./gradlew test`.
- Declare Redpact-provisioned services in `infra/services.json`. Keep extra
  launcher files and configuration in `infra/<dependency>/`.
- Load scripts in `load/` change together with the endpoints they call.
