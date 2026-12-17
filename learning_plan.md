# Kafka lab — learning plan

What to implement, in what order, and how you know each piece is done.
The experiments live in [`docs/kafka_experiments.md`](docs/kafka_experiments.md);
this file is the implementation backlog they motivate. Code TODOs are marked
`TODO(kafka-lab)` — `grep -rn "TODO(kafka-lab)" src/` lists them all.

**Working loop for every phase:** write a hypothesis → run the experiment →
record what actually happened → implement the fix → re-run and measure the
difference. Do not implement a phase before its experiment has shown you the
failure it addresses; the failure is the specification.

---

## Phase 0 — Baseline works

- [ ] `./mvnw test -Dtest='com.example.kafka.*'` passes
- [ ] `docker compose up -d`, app runs with profile `kafka`
- [ ] One order placed via `POST /kafka/orders` flows to a notification log line
- [ ] You can describe the committed offsets for both consumer groups
      (`kafka-consumer-groups.sh --describe`)

Done when: the happy path is boring and you can prove it with offsets, not logs alone.

## Phase 1 — Consumer-side failure experiments (no new code)

Run experiments 1, 6, 3, 4 from `docs/kafka_experiments.md`, in that order.
For each, write down hypothesis / observation / explanation before moving on.

- [ ] Exp. 1: crash before ack → redelivery → double charge after restart
- [ ] Exp. 6: poison message → retries → DLT; measure partition lag during retries
- [ ] Exp. 3: slow consumer → lag growth; effect of a 2nd instance / concurrency=3;
      expulsion when `max.poll.interval.ms` is exceeded
- [ ] Exp. 4: join/leave → rebalance stall time, redeliveries, idle 4th consumer

Done when: you can explain, from your own numbers, why delivery is at-least-once
and where duplicates enter the system.

## Phase 2 — Durable idempotency (database)

Motivated by Phase 1 / experiment 1. TODOs in `PaymentService`,
`NotificationService`.

- [ ] `processed_events` table: `event_id` primary key, plus order id, processed-at
- [ ] Payment row + processed-event row written in **one DB transaction**;
      offset acked only after commit
- [ ] Duplicate delivery hits the unique constraint and is acked without charging
- [ ] Same treatment for notifications (persisted notified ids, or an
      idempotent downstream)
- [ ] DB failure mid-processing leaves the offset uncommitted → redelivery → success

Done when: experiment 1 repeated (kill during pause-before-ack, restart) results
in exactly one charge and one notification, and you can show the rows that prove it.

## Phase 3 — Transactional outbox (dual-write problem)

Motivated by experiment 9. TODO in `OrderService`.

- [ ] Orders persisted in the DB; `POST /kafka/orders` writes order + outbox row
      in one transaction and returns without touching Kafka
- [ ] Outbox relay publishes unpublished rows to `orders` and marks them sent
- [ ] Kill the app between DB commit and relay publish: order is not lost
- [ ] Kill the relay after publish but before marking sent: duplicate event
      downstream — and Phase 2 dedupe absorbs it
- [ ] Decide and document what `UNKNOWN` publish outcomes mean now
      (TODO in `OrderService.publish`)

Done when: no crash point exists where an accepted order silently vanishes,
and you can enumerate the crash points and their outcomes.

## Phase 4 — Retry strategy, DLT replay, rebalancing tuning

Motivated by experiments 6 and 4. TODOs in `KafkaLabConfig`,
`application-kafka.yml`.

- [ ] Compare blocking retries (current) vs `@RetryableTopic` non-blocking
      retries: lag, ordering, time-to-DLT for a poison message
- [ ] DLT inspection + replay: list dead letters with failure headers, fix the
      cause, republish to the original topic, verify single processing
- [ ] `CooperativeStickyAssignor` vs default: rebalance stall and redelivery count
- [ ] Evaluate static membership (`group.instance.id`) for planned restarts

Done when: a poison message no longer stalls its partition longer than a budget
you choose and justify, and dead letters have a documented way back.

## Phase 5 — Observability

Motivated by experiments 3 and 5. TODO in `OrderController`.

- [ ] Consumer lag per group/partition exposed as a metric (Micrometer/Actuator)
- [ ] Publish outcome counters (`PUBLISHED` / `UNKNOWN` / `FAILED`) and latency
- [ ] DLT depth metric; rebalance event logging with assignment diffs
- [ ] One alert rule you can defend: threshold, window, and what action it triggers

Done when: you can detect the Phase 1 slow-consumer scenario from metrics alone,
without reading logs.

## Phase 6 — Integration tests

TODO in `PaymentServiceTest`.

- [ ] Testcontainers Kafka (or EmbeddedKafka) test: order → payment → notification
- [ ] Crash-before-ack redelivery test asserting exactly one charge (Phase 2)
- [ ] Poison message lands in `orders.DLT` with failure headers; partition unblocks
- [ ] Duplicate delivery test at the broker level, not just mocked units

Done when: the behaviours Phases 2–4 rely on fail the build if they regress.

## Phase 7 — Stretch topics

Pick based on interest; each starts with its experiment.

- [ ] **Broker/producer durability** (experiments 5, 2): `acks` × `min.insync.replicas`
      matrix measured under broker kills; write up the availability/durability dial
- [ ] **Ordering** (experiment 7): key choice justified in writing for this pipeline;
      hot-partition measurement with `order-key=customer-id`
- [ ] **Retention/replay** (experiment 8): rebuild a read model by replaying from
      the beginning into a fresh consumer group
- [ ] **Kafka transactions / exactly-once** for the payment hop (TODO in
      `PaymentService.publishPayment`): compare guarantees and cost vs Phase 2
- [ ] **Schema evolution** (TODO in `OrderPlacedEvent`): add a field with old
      messages in flight; evaluate a schema registry with compatibility checks
- [ ] **Security**: SASL/TLS between app and brokers, ACLs per service
      (payment-service may read `orders`, write `payments`, nothing else)

---

## Mentor review checkpoints

Bring each phase for review with: your hypothesis, the numbers you observed,
the code change, and the re-measured numbers. A phase is done when the
evidence says so, not when the code compiles.
