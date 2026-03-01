package com.example.ragApp.controller;

import com.example.ragApp.data.UserProfile;
import com.example.ragApp.dto.UserProfileRequest;

import com.example.ragApp.service.UserProfileService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users")
public class UserProfileController {

    private final UserProfileService userService;

    public UserProfileController(UserProfileService userService) {
        this.userService = userService;
    }

    @PostMapping
    public ResponseEntity<UserProfile> createUser(
            @RequestBody UserProfileRequest request) {

        UserProfile savedUser = userService.saveUser(request);

        return ResponseEntity.ok(savedUser);
    }
}
