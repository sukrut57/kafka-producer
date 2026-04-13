package com.kafka.kafkaproducer.service.kafkaconsumer;

import com.kafka.kafkaproducer.model.Event;
import com.kafka.kafkaproducer.service.metrics.KafkaMetricsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.TopicPartition;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class KafkaListenerService {

    @Value("${spring.kafka.topic.name}")
    private String topic;

    @Autowired
    private KafkaMetricsService metricsService;

    private static final Logger log = LoggerFactory.getLogger(KafkaListenerService.class);

    @KafkaListener(
            topicPartitions = {
                    @TopicPartition(topic = "${spring.kafka.topic.name}", partitions = {"0", "1", "2", "3"})
            },
            groupId = "${spring.kafka.consumer.group-id}"
    )
    public void listenToAllPartitions(Event event,
                                      @Header(KafkaHeaders.RECEIVED_PARTITION) int partition) {
        // Track received message metrics with event type tag
        String eventType = event.getType();
        metricsService.incrementMessageReceived(eventType);
        
        log.info("Received event from partition {}: {}", partition, event);
    }
}
