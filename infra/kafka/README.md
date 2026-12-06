# Kafka dependency

The demo service catalog points to `infra/kafka/compose.yml`. Redpact starts
the official Apache Kafka 4.1.1 image as a single-node KRaft broker on the
workspace network. The launcher advertises the broker's address on that
network, so workspace clients can reach the leader reported in Kafka
metadata. Redpact supplies the initial address via `KAFKA_BOOTSTRAP_SERVERS`.

Run `redpact test kafka` to create a topic, publish a vacancy and read the
record back by its acknowledged offset. The workspace runs the Gradle suite
and keeps the broker in its session. Each test uses a uniquely named topic.

The original `start.sh` is for host-mode clients that need Kafka metadata
to advertise a published loopback port.
