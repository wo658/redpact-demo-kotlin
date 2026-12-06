# Load scenarios

Place k6 scenario scripts in this directory alongside any data they read.
The runner defined in `infra/k6/compose.yml` mounts this directory at
`/scripts`. From the repository root, run a scenario with:

```sh
docker compose -f infra/k6/compose.yml run --rm --no-deps k6 run /scripts/<scenario>.js
```
