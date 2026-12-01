package com.parcelpath.user.config;

import com.parcelpath.user.service.AdminBootstrapService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class AdminBootstrapRunner implements ApplicationRunner {

    private final AdminBootstrapService bootstrapService;
    private final boolean enabled;
    private String universityId;
    private String email;
    private String displayName;
    private String password;

    public AdminBootstrapRunner(AdminBootstrapService bootstrapService,
                                @Value("${parcelpath.bootstrap.admin.enabled:false}") boolean enabled,
                                @Value("${parcelpath.bootstrap.admin.university-id:}") String universityId,
                                @Value("${parcelpath.bootstrap.admin.email:}") String email,
                                @Value("${parcelpath.bootstrap.admin.display-name:}") String displayName,
                                @Value("${parcelpath.bootstrap.admin.password:}") String password) {
        this.bootstrapService = bootstrapService;
        this.enabled = enabled;
        this.universityId = universityId;
        this.email = email;
        this.displayName = displayName;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            bootstrapService.bootstrap(enabled, universityId, email, displayName, password);
        } finally {
            universityId = null;
            email = null;
            displayName = null;
            password = null;
        }
    }
}
