package com.kafka.kafkaproducer.controller;

import com.kafka.kafkaproducer.model.Event;
import com.kafka.kafkaproducer.service.KafkaService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/kafka")
public class KafkaController {

    private final KafkaService kafkaService;

    public KafkaController(KafkaService kafkaService) {
        this.kafkaService = kafkaService;
    }


    @PostMapping("/send-event")
     public ResponseEntity<String> sendMessage(@RequestBody Event event) {
        String response = kafkaService.sendMessage(event);
        System.out.println("TEST");
        return new ResponseEntity<>(response, HttpStatus.OK);
     }
}
