package com.kafka.kafkaproducer.service;

import com.kafka.kafkaproducer.model.Event;
import com.kafka.kafkaproducer.service.metrics.KafkaMetricsService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

@Service
public class KafkaService {

    @Value("${spring.kafka.topic.name}")
    private String topic;

    private final KafkaTemplate<String, Event> kafkaTemplate;
    private final KafkaMetricsService metricsService;

    public KafkaService(KafkaTemplate<String, Event> kafkaTemplate, KafkaMetricsService metricsService) {
        this.kafkaTemplate = kafkaTemplate;
        this.metricsService = metricsService;
    }

    public String sendMessage(Event message) {
        var timerSample = metricsService.startTimer();
        String eventType = message.getType();
        
        try {
            var result = kafkaTemplate
                    .send(topic, message.getEventId(), message)
                    .get(5, java.util.concurrent.TimeUnit.SECONDS);  // ADD TIMEOUT: wait max 5 seconds

            // Record metrics for successful send with event type tag
            metricsService.recordSendTime(timerSample, eventType);
            metricsService.incrementMessageSent(eventType);

            return "Sent to partition: " +
                    result.getRecordMetadata().partition();

        } catch (Exception e) {
            // Record metrics for failed send with event type and error type tags
            String errorType = e.getClass().getSimpleName();
            metricsService.incrementMessageFailed(eventType, errorType);
            e.printStackTrace();
            return "FAILED to send event";
        }
    }


    @EventListener(ApplicationReadyEvent.class)
    public void run() {
        List<Event> eventList = generateEvents(100);
        eventList.forEach(this::sendMessage);
    }

    private List<Event> generateEvents(int count) {
        long now = System.currentTimeMillis();
        var DEVICE_IDS = List.of("forklift1","forklift2","sensor1","sensor2","reader1");
        var TYPES = List.of("FORKLIFT","SENSOR","READER");
        var MIN_VALUE = 5;
        var VAL_RANGE = 95.0;
        Random random = new Random();
        int MAX_TIMESTAMP_OFFSET = 1000000;

        if(count<0){
            throw new IllegalArgumentException("Count cannot be negative");
        }

        return IntStream.range(0,count)
                .mapToObj(obj -> new Event(
                        DEVICE_IDS.get(random.nextInt(DEVICE_IDS.size())),
                        TYPES.get(random.nextInt(TYPES.size())),
                        MIN_VALUE + random.nextDouble() * VAL_RANGE,
                        now - random.nextInt(MAX_TIMESTAMP_OFFSET)
                )).toList();
    }
}
