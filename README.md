# redpact-demo-kotlin

A Kotlin/Spring Boot example for [Redpact](https://github.com/wo658/redpact).
It uses a daycare waitlist to exercise MySQL schema migrations, Redis cache
compatibility and Kafka message replay against isolated services. The full
integration check also exercises OAuth, OpenSearch and a local LLM fixture.

## Run with Redpact

Install the [Redpact CLI and dashboard](https://github.com/wo658/redpact#install-the-cli-and-dashboard).
Use Git, a JDK 21 or later and a running Docker engine. The host JDK runs the
Gradle wrapper to generate the project proposal. Redpact runs the configured
tests inside an Eclipse Temurin 27 workspace.

```sh
git clone https://github.com/wo658/redpact-demo-kotlin.git
cd redpact-demo-kotlin
proposal_dir="$(mktemp -d)"
./gradlew -q projectProposal > "$proposal_dir/project.json"
redpact project check "$proposal_dir/project.json"
```

Review the generated repository path and services, then register the project
on this machine and run its first checks:

```sh
redpact project apply "$proposal_dir/project.json"
redpact test unit
redpact test mysql
```

The MySQL suite exercises the upgrade from duplicate signups to a unique
signup per daycare and user. Open the report link printed by Redpact to
inspect the outcome and logs. For the full configured suite, run
`redpact test --full`. Named runs reuse the workspace between edits.
Run `redpact release` when finished to remove the session and its volume.

To run only the unit suite directly from the cloned repository, use
`./gradlew test` with JDK 21 or later.

## Layout

```text
.redpact/settings.json   tests Redpact runs
src/main/kotlin/         the server
src/test/kotlin/         unit tests and service smoke tests
src/kafkaTest/kotlin/     Kafka integration tests
infra/services.json      catalog of services provisioned by Redpact
infra/<dependency>/      launchers, configuration and usage notes for that dependency
load/                    mount point for optional k6 scripts
```

## Selecting test dependencies

Feature branches start from `main`. Each test names its dependencies in
`uses`. Run a suite by name to provision only what it needs. The unit
suite runs independently of the service catalog.

The Kafka catalog entry uses `infra/kafka/compose.yml`. The standalone k6
runner pins its image in `infra/k6/compose.yml`.

### Hosted LLM smoke test

Run the named test to verify that the Spring application receives its endpoint
and bearer key from the environment and can parse an OpenAI-compatible reply.
The hosted mock accepts this public test key without an account.

```bash
LLM_BASE_URL=https://api.llm-mock.dev/openai/v1 LLM_API_KEY=sk-mock-key-01 redpact test llm-cloud
```

In a cloud runner, inject both variables into the Redpact process. The test
sends a synthetic prompt and checks for the exact echo. The default unit suite
runs independently of the hosted service.

With the local demo service catalog applied, run `redpact test llm-hosted`
to get the public endpoint and test key from the `llm=mock` service variant.
Use `llm-cloud` to verify values supplied by a deployment environment.

## Load test runner

With Docker Compose available, verify the pinned k6 image:

```sh
docker compose -f infra/k6/compose.yml run --rm --no-deps k6 version
```

The runner mounts this checkout's `load/` directory read-only at `/scripts`.
To run a future scenario, replace `version` with `run /scripts/<scenario>.js`.

## Upgrading stored data

| Command | Upgrade exercised on a leased service |
|---|---|
| `redpact test mysql` | Flyway creates the original waitlist, the test inserts pre-upgrade signups (including a retry), and V2 keeps the earliest signup before enforcing uniqueness per daycare and user. A second migration run applies nothing. |
| `redpact test redis` | A v1 reader can still read its numeric value while a v2 reader loads a fresh seats-and-waiting summary, caches it under a separate key, and reuses it until expiry. |
| `redpact test kafka` | Replay an original vacancy record and a record with a notice locale on the same partition. Original consumers can still read the vacancy ID; current consumers use Korean for records without a locale header. |

MySQL migrations ship in `src/main/resources/db/migration/`. A Spring application
given the MySQL service environment applies pending versions at startup. Run
the V1-to-V2 fixture against the Redpact test database. The fixture checks
for empty fixture tables before migrating and drops the tables it creates,
so it can run again in the same session. For a populated deployment, pause
signup writes during V2 so a retry cannot race the new unique index.

Redis key versions belong to the application cache reader. Both formats have
a 60-second TTL. Kafka topic retention is declared in
`infra/kafka/vacancy-topic.properties`; the test creates a disposable
two-partition topic with these settings on the single demo broker.

### Full infrastructure integration test

Run `redpact test all-infra` during development. The Kotlin test obtains an
OAuth token, associates its subject with a temporary MySQL signup, caches the
query result in Redis, publishes and consumes a Kafka vacancy notice, and
indexes the delivered notice in OpenSearch. It sends the resulting synthetic
fixture ID to a local OpenAI-compatible HTTP service and checks the reply.
The test uses a fresh fixture ID on each invocation and cleans up its rows,
cache entry, topic, and search index. It is included in `redpact test --full`.

The local LLM fixture runs inside Docker and requires no host Node.js
installation. To exercise the same workflow with the hosted LLM demo service,
run `redpact test all-infra-hosted`. Only the synthetic prompt is sent as
message content. The standalone k6 runner remains available for load tests.

## Benchmark result

[Retained services during a Kotlin edit loop](docs/retry-benchmark.md) compares Redpact sessions with Testcontainers without reuse.
