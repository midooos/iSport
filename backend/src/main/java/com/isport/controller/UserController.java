package com.isport.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import com.isport.service.ProfileImage;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.isport.dto.MyEventsResponse;
import com.isport.dto.UserResponse;
import com.isport.dto.UserStatsResponse;
import com.isport.dto.UpdateProfileRequest;
import com.isport.dto.ChangePasswordRequest;
import jakarta.validation.Valid;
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

    @GetMapping("/me/photo")
    public ResponseEntity<byte[]> photo(@AuthenticationPrincipal Long userId) {
        return userService.getPhoto(userId)
            .map(this::imageResponse)
            .orElseGet(() -> ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build());
    }

    @PutMapping(value = "/me/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<byte[]> updatePhoto(@AuthenticationPrincipal Long userId,
                                              @RequestParam("photo") MultipartFile file) {
        byte[] image = ProfileImage.normalize(file);
        userService.savePhoto(userId, image);
        return imageResponse(image);
    }

    private ResponseEntity<byte[]> imageResponse(byte[] image) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .contentType(MediaType.IMAGE_PNG).body(image);
    }

    @DeleteMapping("/me/photo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePhoto(@AuthenticationPrincipal Long userId) {
        userService.deletePhoto(userId);
    }

    @PutMapping("/me")
    public UserResponse update(@AuthenticationPrincipal Long userId,
                               @Valid @RequestBody UpdateProfileRequest request) {
        return userService.updateProfile(userId, request);
    }

    @PutMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal Long userId,
                               @Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(userId, request);
    }

    // GET /api/users/me : { id, login, email } de l'utilisateur connecté
    // Le JwtAuthFilter place l'id de l'utilisateur connecté comme « principal »
    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal Long userId) {
        return userService.getCurrentUser(userId);
    }

    @GetMapping("/me/stats")
    public UserStatsResponse myStats(@AuthenticationPrincipal Long userId) {
        return userService.getCurrentUserStats(userId);
    }

    // US-20 : GET /api/users/me/events : { upcoming: [...], past: [...] }
    // Événements que l'utilisateur connecté organise ou auxquels il participe
    @GetMapping("/me/events")
    public MyEventsResponse myEvents(@AuthenticationPrincipal Long userId) {
        return eventService.findMyEvents(userId);
    }
}
