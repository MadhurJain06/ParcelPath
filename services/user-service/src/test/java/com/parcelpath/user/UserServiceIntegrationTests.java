package com.parcelpath.user;

import com.parcelpath.user.dto.CreateUserRequest;
import com.parcelpath.user.entity.Role;
import com.parcelpath.user.entity.User;
import com.parcelpath.user.repository.UserRepository;
import com.parcelpath.user.service.AdminBootstrapService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class UserServiceIntegrationTests {

    private static final String TEST_JWT_SECRET = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    private static final String ADMIN_PASSWORD = "admin-password-for-tests";

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(DockerImageName.parse("postgres:17"))
            .withDatabaseName("parcelpath_users_test")
            .withUsername("test_user")
            .withPassword("test_password");

    @DynamicPropertySource
    static void databaseAndSecrets(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("parcelpath.security.jwt.secret-base64", () -> TEST_JWT_SECRET);
        registry.add("parcelpath.security.jwt.issuer", () -> "http://parcelpath.test/user-service");
        registry.add("parcelpath.security.jwt.audience", () -> "parcelpath-test-api");
        registry.add("parcelpath.bootstrap.admin.enabled", () -> false);
    }

    @Autowired
    MockMvc mockMvc;

    @Autowired
    UserRepository userRepository;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    JwtDecoder jwtDecoder;

    @Autowired
    JwtEncoder jwtEncoder;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    AdminBootstrapService adminBootstrapService;

    private User admin;

    @BeforeEach
    void cleanTestDatabase() {
        jdbcTemplate.update("UPDATE admin_bootstrap_state SET completed_at = NULL, admin_user_id = NULL WHERE id = 1");
        userRepository.deleteAll();
        admin = userRepository.save(new User(UUID.randomUUID(), "admin001", "admin@example.edu",
                "Test Admin", passwordEncoder.encode(ADMIN_PASSWORD), Role.ADMIN, true));
    }

    @Test
    void existingAdminPermanentlyCompletesBootstrapRegardlessOfConfiguredIdentity() {
        long usersBefore = userRepository.count();

        adminBootstrapService.bootstrap(true, "different-admin", "different@example.edu",
                "Different Admin", "different-password");

        assertEquals(usersBefore, userRepository.count());
        assertEquals(admin.getId(), jdbcTemplate.queryForObject(
                "SELECT admin_user_id FROM admin_bootstrap_state WHERE id = 1", UUID.class));
    }

    @Test
    void disabledBootstrapDoesNotCreateAnAccountOrCompleteStateWithoutExistingAdmin() {
        userRepository.deleteAll();

        adminBootstrapService.bootstrap(false, "new-admin", "new@example.edu", "New Admin", "new-password");

        assertEquals(0, userRepository.count());
        assertEquals(null, jdbcTemplate.queryForObject(
                "SELECT completed_at FROM admin_bootstrap_state WHERE id = 1", java.sql.Timestamp.class));
    }

    @Test
    void enabledBootstrapCreatesHashedAdminAndPersistsCompletionTogether() {
        userRepository.deleteAll();
        String password = "one-time-admin-password";

        adminBootstrapService.bootstrap(true, "bootstrap-admin", "bootstrap@example.edu",
                "Bootstrap Admin", password);

        User created = userRepository.findByUniversityId("bootstrap-admin").orElseThrow();
        assertEquals(Role.ADMIN, created.getRole());
        assertTrue(passwordEncoder.matches(password, created.getPasswordHash()));
        assertNotEquals(password, created.getPasswordHash());
        assertEquals(created.getId(), jdbcTemplate.queryForObject(
                "SELECT admin_user_id FROM admin_bootstrap_state WHERE id = 1", UUID.class));
        assertNotNull(jdbcTemplate.queryForObject(
                "SELECT completed_at FROM admin_bootstrap_state WHERE id = 1", java.sql.Timestamp.class));
    }

    @Test
    void completedBootstrapDoesNotResetOrRecreateAdminAfterEnvironmentChanges() {
        userRepository.deleteAll();
        adminBootstrapService.bootstrap(true, "bootstrap-admin", "bootstrap@example.edu",
                "Bootstrap Admin", "original-password");
        User initialAdmin = userRepository.findByUniversityId("bootstrap-admin").orElseThrow();
        String initialHash = initialAdmin.getPasswordHash();
        initialAdmin.changeRole(Role.RECEPTIONIST);
        userRepository.saveAndFlush(initialAdmin);

        adminBootstrapService.bootstrap(true, "changed-admin", "changed@example.edu",
                "Changed Admin", "changed-password");

        assertEquals(1, userRepository.count());
        assertEquals(0, userRepository.findAll().stream().filter(user -> user.getRole() == Role.ADMIN).count());
        assertEquals(initialHash, userRepository.findById(initialAdmin.getId()).orElseThrow().getPasswordHash());
        assertEquals(initialAdmin.getId(), jdbcTemplate.queryForObject(
                "SELECT admin_user_id FROM admin_bootstrap_state WHERE id = 1", UUID.class));
    }

    @Test
    void concurrentBootstrapAttemptsCreateOnlyOneAdmin() throws Exception {
        userRepository.deleteAll();
        int callers = 8;
        CountDownLatch ready = new CountDownLatch(callers);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(callers)) {
            var results = java.util.stream.IntStream.range(0, callers)
                    .mapToObj(index -> executor.submit(() -> {
                        ready.countDown();
                        if (!start.await(10, TimeUnit.SECONDS)) {
                            throw new IllegalStateException("Concurrent bootstrap test did not start.");
                        }
                        adminBootstrapService.bootstrap(true, "concurrent-admin", "concurrent@example.edu",
                                "Concurrent Admin", "concurrent-password");
                        return null;
                    })).toList();
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            for (var result : results) {
                result.get(30, TimeUnit.SECONDS);
            }
        }

        assertEquals(1, userRepository.findAll().stream().filter(user -> user.getRole() == Role.ADMIN).count());
        assertNotNull(jdbcTemplate.queryForObject(
                "SELECT completed_at FROM admin_bootstrap_state WHERE id = 1", java.sql.Timestamp.class));
    }

    @Test
    void migrationCreatesRepositorySchemaAndOneRoleColumn() {
        User persisted = userRepository.findByUniversityId("admin001").orElseThrow();

        assertEquals(Role.ADMIN, persisted.getRole());
        assertNotEquals(ADMIN_PASSWORD, persisted.getPasswordHash());
        assertTrue(passwordEncoder.matches(ADMIN_PASSWORD, persisted.getPasswordHash()));
        assertNotNull(persisted.getCreatedAt());
        assertNotNull(persisted.getUpdatedAt());
    }

    @Test
    void databaseRejectsAValueRepresentingMultipleRoles() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "UPDATE users SET role = 'ADMIN,STUDENT' WHERE id = ?", admin.getId()));
    }

    @Test
    void jwtDecoderRejectsWrongAudienceExpiredAndInvalidSignature() {
        Instant now = Instant.now();
        String wrongAudience = encodeToken("different-audience", now.plusSeconds(300));
        String expired = encodeToken("parcelpath-test-api", now.minusSeconds(3600));
        String valid = encodeToken("parcelpath-test-api", now.plusSeconds(300));
        String[] segments = valid.split("\\.");
        String signature = segments[2];
        String invalidSignature = segments[0] + "." + segments[1] + "."
                + (signature.startsWith("A") ? "B" : "A") + signature.substring(1);

        assertThrows(JwtException.class, () -> jwtDecoder.decode(wrongAudience));
        assertThrows(JwtException.class, () -> jwtDecoder.decode(expired));
        assertThrows(JwtException.class, () -> jwtDecoder.decode(invalidSignature));
    }

    @Test
    void loginIssuesHs256TokenWithApprovedClaimsAndTokenAllowsSelfRead() throws Exception {
        String token = login("admin001", ADMIN_PASSWORD);
        Jwt decoded = jwtDecoder.decode(token);

        assertEquals(admin.getId().toString(), decoded.getSubject());
        assertEquals("ADMIN", decoded.getClaimAsString("role"));
        assertEquals("http://parcelpath.test/user-service", decoded.getIssuer().toString());
        assertTrue(decoded.getAudience().contains("parcelpath-test-api"));
        assertNotNull(decoded.getIssuedAt());
        assertNotNull(decoded.getExpiresAt());

        mockMvc.perform(get("/api/v1/users/{id}", admin.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void incorrectCredentialsAndInactiveUsersCannotAuthenticate() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"universityId\":\"admin001\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));

        String adminToken = login("admin001", ADMIN_PASSWORD);
        UserResponseFixture student = createStudent(adminToken, "student001");
        mockMvc.perform(patch("/api/v1/users/{id}/active", student.id())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"universityId\":\"student001\",\"password\":\"student-password\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginDoesNotAllowBcryptToSilentlyTruncateLongPasswords() throws Exception {
        String password = "a".repeat(72);
        userServiceCreate("student-long", "student-long@example.edu", password);

        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"universityId\":\"student-long\",\"password\":\"%s\"}"
                                .formatted(password + "x")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void adminProvisioningRoleAssignmentAndAuthorizationWork() throws Exception {
        String adminToken = login("admin001", ADMIN_PASSWORD);
        UserResponseFixture student = createStudent(adminToken, "student002");
        String studentToken = login("student002", "student-password");

        mockMvc.perform(post("/api/v1/users").header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserJson("student003", "student3@example.edu", "STUDENT")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/users/{id}", admin.getId())
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/users/{id}/role", student.id())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"RECEPTIONIST\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("RECEPTIONIST"));

        assertEquals(Role.RECEPTIONIST, userRepository.findById(student.id()).orElseThrow().getRole());
    }

    @Test
    void invalidRoleAndDuplicateAccountsReturnSafeClientErrors() throws Exception {
        String adminToken = login("admin001", ADMIN_PASSWORD);
        mockMvc.perform(post("/api/v1/users").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserJson("student004", "student4@example.edu", "ADMIN,STUDENT")))
                .andExpect(status().isBadRequest());

        createStudent(adminToken, "student005");
        mockMvc.perform(post("/api/v1/users").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserJson("student005", "another@example.edu", "STUDENT")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("password"))));

        mockMvc.perform(post("/api/v1/users").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"universityId\":\"\",\"email\":\"bad\",\"displayName\":\"\",\"password\":\"\",\"role\":\"STUDENT\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void repositoryEnforcesUniqueUniversityIdConstraint() {
        User duplicate = new User(UUID.randomUUID(), admin.getUniversityId(), "different@example.edu",
                "Duplicate", passwordEncoder.encode("a-password"), Role.RECEPTIONIST, true);
        assertThrows(DataIntegrityViolationException.class, () -> userRepository.saveAndFlush(duplicate));
    }

    private String login(String universityId, String password) throws Exception {
        String body = "{\"universityId\":\"%s\",\"password\":\"%s\"}".formatted(universityId, password);
        String json = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andReturn().getResponse().getContentAsString();
        Matcher matcher = Pattern.compile("\\\"accessToken\\\":\\\"([^\\\"]+)\\\"").matcher(json);
        if (!matcher.find()) {
            throw new AssertionError("Login response did not contain an access token.");
        }
        return matcher.group(1);
    }

    private UserResponseFixture createStudent(String adminToken, String universityId) throws Exception {
        String email = universityId + "@example.edu";
        String result = mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserJson(universityId, email, "STUDENT")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        Matcher matcher = Pattern.compile("\\\"id\\\":\\\"([^\\\"]+)\\\"").matcher(result);
        if (!matcher.find()) {
            throw new AssertionError("User response did not contain an id.");
        }
        return new UserResponseFixture(UUID.fromString(matcher.group(1)));
    }

    private void userServiceCreate(String universityId, String email, String password) {
        userRepository.save(new User(UUID.randomUUID(), universityId, email, "Long Password User",
                passwordEncoder.encode(password), Role.STUDENT, true));
    }

    private String createUserJson(String universityId, String email, String role) {
        return "{\"universityId\":\"%s\",\"email\":\"%s\",\"displayName\":\"Test User\",\"password\":\"student-password\",\"role\":\"%s\"}"
                .formatted(universityId, email, role);
    }

    private String encodeToken(String tokenAudience, Instant expiresAt) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("http://parcelpath.test/user-service")
                .subject(admin.getId().toString())
                .audience(List.of(tokenAudience))
                .issuedAt(expiresAt.minusSeconds(3600))
                .expiresAt(expiresAt)
                .claim("role", "ADMIN")
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).type("JWT").build(), claims)).getTokenValue();
    }

    private record UserResponseFixture(UUID id) {
    }
}
