package com.parcelpath.user.service;

import com.parcelpath.user.dto.CreateUserRequest;
import com.parcelpath.user.entity.Role;
import com.parcelpath.user.entity.User;
import com.parcelpath.user.exception.DuplicateResourceException;
import com.parcelpath.user.exception.InvalidRequestException;
import com.parcelpath.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceUnitTests {

    @Mock
    UserRepository userRepository;

    @Mock
    PasswordEncoder passwordEncoder;

    @InjectMocks
    UserService userService;

    @Test
    void createStoresOneRoleAndAnEncodedPassword() {
        CreateUserRequest request = new CreateUserRequest(
                " s12345 ", "STUDENT@example.edu", " Student Name ", "correct-horse", Role.STUDENT);
        when(userRepository.existsByUniversityId("s12345")).thenReturn(false);
        when(userRepository.existsByEmail("student@example.edu")).thenReturn(false);
        when(passwordEncoder.encode("correct-horse")).thenReturn("{bcrypt}encoded");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = userService.create(request);

        assertEquals("s12345", result.universityId());
        assertEquals("student@example.edu", result.email());
        assertEquals(Role.STUDENT, result.role());
        verify(passwordEncoder).encode("correct-horse");
        verify(userRepository).save(any(User.class));
    }

    @Test
    void duplicateUniversityIdIsRejectedBeforeSaving() {
        when(userRepository.existsByUniversityId("s12345")).thenReturn(true);
        CreateUserRequest request = new CreateUserRequest(
                "s12345", "student@example.edu", "Student", "correct-horse", Role.STUDENT);

        assertThrows(DuplicateResourceException.class, () -> userService.create(request));
        verify(userRepository, never()).save(any());
    }

    @Test
    void passwordLongerThanBcryptByteLimitIsRejected() {
        when(userRepository.existsByUniversityId("s12345")).thenReturn(false);
        when(userRepository.existsByEmail("student@example.edu")).thenReturn(false);
        String multibytePassword = "é".repeat(37);
        CreateUserRequest request = new CreateUserRequest(
                "s12345", "student@example.edu", "Student", multibytePassword, Role.STUDENT);

        assertThrows(InvalidRequestException.class, () -> userService.create(request));
        verify(passwordEncoder, never()).encode(any());
    }

    @Test
    void roleIsExactlyOneEnumValue() {
        User user = new User(UUID.randomUUID(), "s12345", "student@example.edu", "Student",
                "encoded", Role.STUDENT, true);

        assertEquals(Role.STUDENT, user.getRole());
    }
}
