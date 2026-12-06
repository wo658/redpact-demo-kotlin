# Storage checks

The Kotlin demo's Redpact project provides two independent Docker services.
Run either from a worktree with the project registered on this machine:

| Command | Service | Verified behavior |
| --- | --- | --- |
| `redpact test mysql` | MySQL 8.4 | The application database user can create a temporary table, insert a waitlist position, and read it back over JDBC. |
| `redpact test redis` | Redis 7 | Lettuce can store availability with a TTL, retrieve it, and delete it. |

Redpact injects the host and random published port for each service:
`MYSQL_HOST`, `MYSQL_PORT`, `REDIS_HOST`, and `REDIS_PORT`. The MySQL
service also exports `CHANNEL_DB_NAME`, `CHANNEL_DB_USER`, and
`CHANNEL_DB_PASSWORD` for its disposable database. The checks use these
values directly so a missing service cannot fall back to another database.

`redpact test unit` runs the dependency-free suite. `redpact test --full`
includes both storage checks. The temporary MySQL table belongs to its
connection; each Redis run uses a unique key with a short expiration.
