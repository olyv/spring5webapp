package com.example.kafka;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Applies the configured failure injection for a consumer. Keeping this in one
 * place means the services below read as the "happy path" plus three explicit
 * places where an experiment can make them misbehave.
 */
@Component
@Profile("kafka")
public class FailureInjector {

    private static final Logger log = LoggerFactory.getLogger(FailureInjector.class);

    /** Simulates slow processing (consumer lag, max.poll.interval, rebalancing). */
    public void maybeDelay(String service, KafkaLabProperties.Consumer settings) {
        sleep(service, "processing delay", settings.delay());
    }

    /** Simulates a poison message: matching orders fail on every attempt. */
    public void maybeFail(String service, KafkaLabProperties.Consumer settings, String orderId) {
        String prefix = settings.failForOrderPrefix();
        if (!prefix.isEmpty() && orderId.startsWith(prefix)) {
            throw new IllegalStateException(
                    service + " injected failure for order " + orderId + " (prefix '" + prefix + "')");
        }
    }

    /**
     * Sleeps after the side effect and before the offset is committed. Kill the
     * process during this window to observe redelivery of a message whose work
     * was already done.
     */
    public void pauseBeforeAck(String service, KafkaLabProperties.Consumer settings, String orderId) {
        if (!settings.pauseBeforeAck().isZero()) {
            log.warn("[{}] side effect done for order {}, pausing {} before ack — kill me now to force redelivery",
                    service, orderId, settings.pauseBeforeAck());
            sleep(service, "pause before ack", settings.pauseBeforeAck());
        }
    }

    private void sleep(String service, String what, Duration duration) {
        if (duration.isZero() || duration.isNegative()) {
            return;
        }
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(service + " interrupted during " + what, e);
        }
    }
}
