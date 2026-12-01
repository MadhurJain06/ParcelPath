package com.parcelpath.user.controller;

import com.parcelpath.user.dto.CreateUserRequest;
import com.parcelpath.user.dto.UpdateActiveRequest;
import com.parcelpath.user.dto.UpdateRoleRequest;
import com.parcelpath.user.dto.UserResponse;
import com.parcelpath.user.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping
    public ResponseEntity<UserResponse> create(@Valid @RequestBody CreateUserRequest request) {
        UserResponse created = userService.create(request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{userId}").buildAndExpand(created.id()).toUri()).body(created);
    }

    @GetMapping("/{userId}")
    public UserResponse get(@PathVariable UUID userId, Authentication authentication) {
        return userService.get(userId, authentication);
    }

    @PatchMapping("/{userId}/active")
    public UserResponse setActive(@PathVariable UUID userId,
                                  @Valid @RequestBody UpdateActiveRequest request) {
        return userService.setActive(userId, request);
    }

    @PutMapping("/{userId}/role")
    public UserResponse setRole(@PathVariable UUID userId,
                                @Valid @RequestBody UpdateRoleRequest request) {
        return userService.setRole(userId, request);
    }
}
