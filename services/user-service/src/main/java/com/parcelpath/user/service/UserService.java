package com.parcelpath.user.service;

import com.parcelpath.user.dto.CreateUserRequest;
import com.parcelpath.user.dto.UpdateActiveRequest;
import com.parcelpath.user.dto.UpdateRoleRequest;
import com.parcelpath.user.dto.UserResponse;
import com.parcelpath.user.entity.User;
import com.parcelpath.user.exception.DuplicateResourceException;
import com.parcelpath.user.exception.InvalidRequestException;
import com.parcelpath.user.exception.ResourceNotFoundException;
import com.parcelpath.user.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

@Service
@Transactional
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public UserResponse create(CreateUserRequest request) {
        String universityId = request.universityId().strip();
        String email = request.email().strip().toLowerCase(java.util.Locale.ROOT);
        if (userRepository.existsByUniversityId(universityId)) {
            throw new DuplicateResourceException("A user with this universityId already exists.");
        }
        if (userRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("A user with this email already exists.");
        }
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new InvalidRequestException("Password must be no more than 72 UTF-8 bytes for BCrypt.");
        }

        User user = new User(UUID.randomUUID(), universityId, email, request.displayName().strip(),
                passwordEncoder.encode(request.password()), request.role(), true);
        return UserResponse.from(userRepository.save(user));
    }

    @Transactional(readOnly = true)
    public UserResponse get(UUID userId, Authentication authentication) {
        boolean admin = authentication.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"));
        if (!admin && !authentication.getName().equals(userId.toString())) {
            throw new AccessDeniedException("Access is not permitted.");
        }
        return UserResponse.from(findUser(userId));
    }

    public UserResponse setActive(UUID userId, UpdateActiveRequest request) {
        User user = findUser(userId);
        user.setActive(request.active());
        return UserResponse.from(user);
    }

    public UserResponse setRole(UUID userId, UpdateRoleRequest request) {
        User user = findUser(userId);
        user.changeRole(request.role());
        return UserResponse.from(user);
    }

    private User findUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User was not found."));
    }
}
