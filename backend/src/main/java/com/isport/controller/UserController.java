package com.isport.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.isport.dto.MyEventsResponse;
import com.isport.dto.UserResponse;
import com.isport.service.EventService;
import com.isport.service.UserService;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;
    private final EventService eventService;

    public UserController(UserService userService, EventService eventService) {
        this.userService = userService;
        this.eventService = eventService;
    }

    // GET /api/users/me : { id, login, email } de l'utilisateur connecté
    // Le JwtAuthFilter place l'id de l'utilisateur connecté comme « principal »
    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal Long userId) {
        return userService.getCurrentUser(userId);
    }

    // US-20 : GET /api/users/me/events : { upcoming: [...], past: [...] }
    // Événements que l'utilisateur connecté organise ou auxquels il participe
    @GetMapping("/me/events")
    public MyEventsResponse myEvents(@AuthenticationPrincipal Long userId) {
        return eventService.findMyEvents(userId);
    }
}
