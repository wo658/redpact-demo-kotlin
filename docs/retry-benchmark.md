# Retained services during a Kotlin edit loop

Measured on December 6, 2026. With MySQL and Redis, two retries took **7.17 s with a Redpact session** and **21.81 s with Testcontainers without reuse**. Most of the difference came from starting fresh services on each retry.

## Results

Times are in seconds. Each column is the median of three sessions per method. Session time includes the first failure, both retries, and final cleanup.

| Method | First failure | Two retries | Full session |
| --- | ---: | ---: | ---: |
| Redpact (keep session) | 29.60 | 7.17 | 38.42 |
| Testcontainers (no reuse) | 31.11 | 21.81 | 53.42 |

| Method | Round | First failure | Second failure | Final pass | Final cleanup | Full session |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Redpact (keep session) | 1 | 29.60 | 3.89 | 3.92 | 1.02 | 38.42 |
| Redpact (keep session) | 2 | 30.41 | 3.65 | 3.52 | 0.97 | 38.55 |
| Redpact (keep session) | 3 | 27.94 | 3.63 | 3.36 | 0.96 | 35.88 |
| Testcontainers (no reuse) | 1 | 31.15 | 10.93 | 10.87 | 0.47 | 53.42 |
| Testcontainers (no reuse) | 2 | 31.11 | 11.78 | 10.53 | 0.45 | 53.87 |
| Testcontainers (no reuse) | 3 | 31.07 | 11.52 | 9.62 | 0.40 | 52.61 |

## What was measured

Each session began with a clean build directory, private Gradle home, and fresh service data. Both methods used the same Linux Temurin 27 image, Gradle 9.9.3, cached dependencies, MySQL 8.4, Redis 7 Alpine, and a Kotlin demo fixture enlarged by 128 MiB across 4,096 files. Half of the added bytes were Gradle resources. The workspace and Gradle daemon persisted across three separate Gradle invocations.

Each invocation checked that MySQL rejected a duplicate signup and that Redis evicted only the requested daycare’s cached value. The first implementation left the target stale. The second evicted its neighbor too. The final edit passed both checks. Gradle marked resource processing up to date on every retry.

Redpact reused the same MySQL and Redis containers across the three invocations and compared failures against a cached passing base result. Testcontainers created one fresh service pair per JUnit class invocation and removed it even when an assertion failed. That cleanup is already included in each invocation. Across the two retries, preparing those services took a median of 14.35 s.

## Trade-off and limits

Retaining services uses memory between test runs. Redpact’s default idle timeout stops inactive session containers after 30 minutes. Memory savings and idle shutdown were not measured here. The Redpact measurements came from an earlier run on the same Docker engine and image versions. With three sessions per method at different times, these timings describe this workload.
