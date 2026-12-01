package com.parcelpath.user.service;

import com.parcelpath.user.dto.CreateUserRequest;
import com.parcelpath.user.entity.AdminBootstrapState;
import com.parcelpath.user.entity.Role;
import com.parcelpath.user.repository.AdminBootstrapStateRepository;
import com.parcelpath.user.repository.UserRepository;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminBootstrapService {

    private final AdminBootstrapStateRepository stateRepository;
    private final UserRepository userRepository;
    private final UserService userService;
    private final Validator validator;

    public AdminBootstrapService(AdminBootstrapStateRepository stateRepository,
                                 UserRepository userRepository,
                                 UserService userService,
                                 Validator validator) {
        this.stateRepository = stateRepository;
        this.userRepository = userRepository;
        this.userService = userService;
        this.validator = validator;
    }

    @Transactional
    public void bootstrap(boolean enabled, String universityId, String email,
                          String displayName, String password) {
        AdminBootstrapState state = stateRepository.lockSingleton(AdminBootstrapState.SINGLETON_ID)
                .orElseThrow(() -> new IllegalStateException("Admin bootstrap state is missing."));
        if (state.isCompleted()) {
            return;
        }

        var existingAdmin = userRepository.findFirstByRole(Role.ADMIN);
        if (existingAdmin.isPresent()) {
            state.complete(existingAdmin.get().getId());
            return;
        }
        if (!enabled) {
            return;
        }

        CreateUserRequest request = new CreateUserRequest(universityId, email, displayName, password, Role.ADMIN);
        if (!validator.validate(request).isEmpty()) {
            throw new IllegalStateException("Admin bootstrap is enabled, but its configuration is incomplete or invalid.");
        }

        state.complete(userService.create(request).id());
    }
}
