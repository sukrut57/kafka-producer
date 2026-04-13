package com.kafka.kafkaproducer.service.metrics;

import io.micrometer.core.instrument.*;
import org.springframework.stereotype.Service;

@Service
public class KafkaMetricsService {

    private final MeterRegistry meterRegistry;

    public KafkaMetricsService(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    // ---------------------------
    // COUNTERS
    // ---------------------------

    public void incrementMessageSent(String eventType) {
        Counter.builder("kafka_messages_sent_total")
                .description("Total number of messages sent to Kafka")
                .tags("service", "kafka-producer",
                        "operation", "send",
                        "event_type", eventType)
                .register(meterRegistry)
                .increment();
    }

    public void incrementMessageFailed(String eventType, String errorType) {
        Counter.builder("kafka_messages_failed_total")
                .description("Total number of failed Kafka messages")
                .tags("service", "kafka-producer",
                        "operation", "send",
                        "event_type", eventType,
                        "error_type", errorType)
                .register(meterRegistry)
                .increment();
    }

    public void incrementMessageReceived(String eventType) {
        Counter.builder("kafka_messages_received_total")
                .description("Total number of messages received from Kafka")
                .tags("service", "kafka-producer",
                        "operation", "receive",
                        "event_type", eventType)
                .register(meterRegistry)
                .increment();
    }

    // ---------------------------
    // TIMER
    // ---------------------------

    public Timer.Sample startTimer() {
        return Timer.start(meterRegistry);
    }

    public void recordSendTime(Timer.Sample sample, String eventType) {
        Timer timer = Timer.builder("kafka_message_send_duration_seconds")
                .description("Time taken to send messages to Kafka in seconds")
                .tags("service", "kafka-producer",
                        "operation", "send",
                        "event_type", eventType)
                .publishPercentiles(0.5, 0.95, 0.99) // 🔥 useful for Grafana
                .register(meterRegistry);

        sample.stop(timer);
    }
}

/*
* up{job="kubernetes-pods", app="kafka-producer"}
* */