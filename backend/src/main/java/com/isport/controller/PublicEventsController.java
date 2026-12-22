package com.isport.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.isport.dto.PublicEventResponse;
import com.isport.service.EventService;

@RestController
public class PublicEventsController {
    private final EventService events;

    public PublicEventsController(EventService events) {
        this.events = events;
    }

    @GetMapping("/api/public/events")
    public List<PublicEventResponse> preview(@RequestParam(required = false) String sport) {
        return events.publicPreview(sport);
    }
}
