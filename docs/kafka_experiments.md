# Kafka failure lab — hypothesis-driven experiments

Pipeline under test (package `com.example.kafka`, profile `kafka`):

```
POST /kafka/orders
      |
 OrderService --(orders)--> PaymentService --(payments)--> NotificationService
```

Business logic is intentionally trivial. The subject of study is what the
system does when things go wrong, and *why*.

## Method

For every scenario, write down before you run it:

1. **Hypothesis** — what you expect, in one sentence, with the mechanism.
2. **Failure injection** — exactly one change from the baseline.
3. **Observation** — logs, offsets, lag, ISR, DLT contents. Numbers, not vibes.
4. **Explanation** — reconcile observation with hypothesis. Where they differ
   is where the learning is.
5. **Knob** — the config/code change that would alter the outcome, and its cost.

Baseline configuration (the "safe" defaults in `application-kafka.yml`):
`acks=all`, idempotent producer, manual offset commits after the side effect,
`auto-offset-reset=earliest`, topics with 3 partitions / replication factor 3 /
`min.insync.replicas=2`, error handler = 3 retries then dead-letter topic.

## Setup

```bash
docker compose up -d                 # 3 KRaft brokers on localhost:9092/9093/9094
./mvnw spring-boot:run -Dspring-boot.run.profiles=kafka

curl -X POST localhost:8080/kafka/orders -H 'Content-Type: application/json' \
     -d '{"customerId":"cust-1","amount":42.50}'
curl -X POST 'localhost:8080/kafka/orders/batch?count=100&customerId=cust-1'
curl localhost:8080/kafka/lab/status
```

Useful observation commands (run inside a broker container):

```bash
docker compose exec kafka1 /opt/kafka/bin/kafka-topics.sh \
  --bootstrap-server kafka1:19092 --describe --topic orders
docker compose exec kafka1 /opt/kafka/bin/kafka-consumer-groups.sh \
  --bootstrap-server kafka1:19092 --describe --group payment-service
docker compose exec kafka1 /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server kafka1:19092 --topic orders.DLT --from-beginning
```

A second app instance (for rebalancing): 
`./mvnw spring-boot:run -Dspring-boot.run.profiles=kafka -Dspring-boot.run.arguments=--server.port=8081`

Failure-injection knobs (`kafka.lab.*`, override on the command line, e.g.
`--kafka.lab.consumer.delay=2s`): `consumer.delay`,
`consumer.fail-for-order-prefix`, `consumer.pause-before-ack`, and the same
three under `notification.*`. Plus `kafka.lab.order-key=order-id|customer-id`.

---

## 1. Consumer crashes during processing

**Investigate:** message redelivery, offset commits, duplicate processing.

- Hypothesis: because the offset is committed only after the payment is
  published, killing the app after the side effect but before the ack causes
  redelivery — and because the dedupe set is in-memory, the order is charged
  twice.
- Inject: start with `--kafka.lab.consumer.pause-before-ack=30s`, place an
  order, wait for the "pausing before ack" warning, `kill -9` the app,
  restart it (without the pause).
- Observe: the same `eventId` received again; a second payment event with the
  same `sourceEventId`; two notifications. Check the committed offset before
  and after with `kafka-consumer-groups.sh --describe`.
- Explain: at-least-once delivery is the consequence of commit-after-process.
  Commit-before-process would flip the failure to message *loss*. Exactly-once
  side effects are not a Kafka setting; they come from idempotent consumers.
- Variation: redeliver *without* restarting (let the pause finish after a
  rebalance) and watch the in-memory dedupe actually work — then ask what it
  is worth.

## 2. Producer loses connection

**Investigate:** retries, acknowledgments, delivery guarantees.

- Hypothesis: with `acks=all` and retries, stopping the partition leader
  mid-publish either eventually succeeds (after leader election) or the HTTP
  call returns `UNKNOWN` — never a false success.
- Inject: place orders in a loop, `docker compose stop kafka1` (check which
  broker leads the partition first), keep placing orders. Then stop a second
  broker and try again.
- Observe: publish latency, `PUBLISHED` vs `UNKNOWN` vs `FAILED` outcomes,
  whether "unknown" orders later appear in the topic. Compare with
  `spring.kafka.producer.acks=1` and `acks=0`.
- Explain: a timeout means the outcome is ambiguous; the record may have been
  appended. The idempotent producer dedupes retries *within one producer
  session* — it does not make an application-level retry of the HTTP request safe.
- Knobs: `delivery.timeout.ms`, `request.timeout.ms`, `retries`, `acks`.

## 3. Consumer processes messages slowly

**Investigate:** consumer lag, backpressure, partition assignment.

- Hypothesis: with a 2s processing delay and one consumer thread, lag grows
  roughly linearly; Kafka itself applies no backpressure to producers — the
  topic just accumulates.
- Inject: `--kafka.lab.consumer.delay=2s`, then `POST /kafka/orders/batch?count=100`.
- Observe: `LAG` per partition over time; which partitions drain and which
  wait; what happens when you start a second instance or set
  `spring.kafka.listener.concurrency=3`.
- Explain: throughput ceiling = partitions × per-partition speed. A 4th
  consumer in the group gets no partitions. Then set `max.poll.interval.ms`
  below `delay × max.poll.records` and watch the consumer get expelled and
  its work redelivered — slow becomes duplicate.
- Knobs: `max.poll.records`, `max.poll.interval.ms`, listener concurrency,
  partition count (note: partitions can be added, never removed).

## 4. Multiple consumers join or leave

**Investigate:** consumer group rebalancing.

- Hypothesis: starting/stopping instances triggers rebalances that pause
  consumption for the whole group and can cause redelivery of in-flight records.
- Inject: run two instances, place a batch, kill one mid-processing
  (combine with `pause-before-ack`), restart it, start a third and a fourth.
- Observe: partition assignment in the logs, how long consumption stalls,
  duplicate deliveries, the idle 4th consumer.
- Explain: eager vs cooperative rebalancing; why `session.timeout.ms` vs
  `heartbeat.interval.ms` trades detection speed against false positives;
  static membership (`group.instance.id`) for planned restarts.
- Knob: `partition.assignment.strategy` (try `CooperativeStickyAssignor`).

## 5. Broker becomes unavailable

**Investigate:** replication, leader election, availability.

- Hypothesis: losing one of three brokers is a non-event for acknowledged
  writes (RF=3, min ISR=2, `acks=all`); losing two makes writes fail rather
  than silently accept data that could be lost.
- Inject: `docker compose stop kafka2` during a batch; then stop `kafka3` too.
- Observe: `kafka-topics.sh --describe` — leader changes, ISR shrinking;
  producer errors (`NotEnoughReplicasException`) when ISR < min.insync;
  recovery and ISR catch-up after `docker compose start`.
- Explain: the availability/durability dial: `min.insync.replicas=1` would
  keep accepting writes with one broker left — and could lose them.
  Unclean leader election is the extreme end of that dial.
- Variation: recreate topics with replication factor 1 and repeat. Feel the difference.

## 6. Message processing repeatedly fails

**Investigate:** retry strategies, dead-letter topics.

- Hypothesis: a poison message blocks its partition during retries
  (head-of-line blocking), then lands in `orders.DLT` with its offset
  committed, unblocking the partition — at the cost of ordering for that key.
- Inject: `--kafka.lab.consumer.fail-for-order-prefix=poison-`, then place
  orders `poison-1`, then normal orders with keys hashing to the same partition.
- Observe: retry cadence in the logs (3 × 1s from `KafkaLabConfig`), lag on
  that partition only, the DLT record and its headers (original topic,
  partition, offset, exception), later messages flowing again.
- Explain: blocking retries vs non-blocking retry topics (Spring Kafka
  `@RetryableTopic`); when a DLT is a safety net vs a place messages go to be
  forgotten; what a DLT replay tool would need.
- Knobs: `FixedBackOff` interval/attempts in `KafkaLabConfig`.

## 7. Messages arrive unexpectedly (ordering)

**Investigate:** ordering guarantees, partition keys.

- Hypothesis: order is preserved only within a partition. Keying by `orderId`
  orders events per order; keying by `customerId` orders per customer but a
  hot customer saturates one partition; no key = no ordering at all.
- Inject: batch of 100 for one customer with `kafka.lab.order-key=customer-id`
  and a payment delay; repeat with `order-id`; compare per-partition counts
  and completion order in the logs.
- Observe: partition distribution, whether notifications for one customer
  arrive in publish order, total drain time in both modes.
- Explain: producer-side ordering across retries (idempotence +
  `max.in.flight.requests.per.connection`), and why a retry/DLT detour in
  scenario 6 breaks ordering even with the right key.
- Question to answer in writing: for this pipeline, which ordering do you
  actually need — per order, per customer, or none?

## 8. Consumer restarts after downtime

**Investigate:** offset recovery and retention.

- Hypothesis: a consumer group that was down resumes from its committed
  offset — unless retention deleted the data first, in which case
  `auto-offset-reset` decides between replaying everything and skipping to now.
- Inject: stop the app, place 50 orders, start the app: it drains the backlog.
  Then stop the app, wait past the 1-hour retention in `docker-compose.yml`
  (or lower it), restart. Repeat with `auto-offset-reset=latest` and with a
  fresh group id.
- Observe: where consumption resumes in each case; offset-expiry behaviour
  (`offsets.retention.minutes` for the group itself).
- Explain: Kafka is a log with retention, not a queue: "downtime" is safe only
  within the retention window, and replay-from-beginning is a feature you can
  use deliberately (rebuild a read model) or trigger accidentally.

## 9. Database transaction fails (stage 2 — not in the skeleton yet)

**Investigate:** consistency between Kafka and a database.

The skeleton deliberately has no database in the Kafka path and dedupes in
memory, which scenario 1 shows is not enough. Stage 2 adds:

- a `processed_events(event_id PRIMARY KEY, ...)` table written in the same
  DB transaction as the payment row — the unique constraint is the idempotency
  mechanism, and the offset is acked only after commit;
- then the dual-write problem in `OrderService`: writing the order row and
  publishing to Kafka are two systems with no shared transaction. Crash
  between them and they disagree. The standard answer is the transactional
  outbox (order + outbox row in one DB transaction, a relay publishes), with
  Kafka transactions / exactly-once semantics as the alternative to evaluate
  for the consume-transform-produce hop (`PaymentService`).

Hypotheses to test there: duplicate delivery after restart no longer double-
charges; a DB failure mid-processing leaves the offset uncommitted and the
message redelivered; an outbox relay crash produces duplicates downstream but
never loses an order.

---

## Suggested order

1 → 6 → 3 → 4 → 5 → 2 → 7 → 8 → 9. Start with the consumer-side semantics
(redelivery, poison messages, lag, rebalancing), then broker/producer
durability, then ordering/retention, and finish with the database, where most
of the real design work lives.
