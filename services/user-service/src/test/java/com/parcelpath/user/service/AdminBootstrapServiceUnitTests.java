package com.parcelpath.user.service;

import com.parcelpath.user.entity.AdminBootstrapState;
import com.parcelpath.user.entity.Role;
import com.parcelpath.user.repository.AdminBootstrapStateRepository;
import com.parcelpath.user.repository.UserRepository;
import jakarta.validation.Validation;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminBootstrapServiceUnitTests {

    @Mock
    AdminBootstrapStateRepository stateRepository;

    @Mock
    UserRepository userRepository;

    @Mock
    UserService userService;

    private static final jakarta.validation.ValidatorFactory VALIDATOR_FACTORY =
            Validation.buildDefaultValidatorFactory();
    private AdminBootstrapService bootstrapService;
    private AdminBootstrapState state;

    @BeforeEach
    void setUp() {
        bootstrapService = new AdminBootstrapService(stateRepository, userRepository,
                userService, VALIDATOR_FACTORY.getValidator());
        state = org.mockito.Mockito.mock(AdminBootstrapState.class);
        when(stateRepository.lockSingleton(AdminBootstrapState.SINGLETON_ID)).thenReturn(Optional.of(state));
    }

    @AfterAll
    static void closeValidatorFactory() {
        VALIDATOR_FACTORY.close();
    }

    @Test
    void disabledBootstrapLeavesPendingStateAndDoesNotCreateAdmin() {
        bootstrapService.bootstrap(false, "", "", "", "");

        verify(state, never()).complete(any());
        verify(userService, never()).create(any());
    }

    @Test
    void enabledBootstrapRejectsMissingCredentialsWithoutCreatingAdmin() {
        assertThrows(IllegalStateException.class,
                () -> bootstrapService.bootstrap(true, "", "", "", ""));

        verify(state, never()).complete(any());
        verify(userService, never()).create(any());
    }

    @Test
    void completedBootstrapNeverReadsOrCreatesAnotherAdmin() {
        when(state.isCompleted()).thenReturn(true);

        bootstrapService.bootstrap(true, "changed-id", "changed@example.edu", "Changed", "changed-password");

        verify(userRepository, never()).findFirstByRole(any());
        verify(userService, never()).create(any());
    }
}
