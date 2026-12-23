package com.nodeshare.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nodeshare.application.port.AuthenticatedUser;
import com.nodeshare.application.port.TokenProvider;
import com.nodeshare.domain.model.User;
import com.nodeshare.domain.repository.UserRepository;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * Full-stack PostgreSQL + MockMvc integration tests for registration, login, validation, and error handling.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class AuthControllerPostgresIT {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"));

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TokenProvider tokenProvider;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void configureDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @BeforeEach
    void cleanTables() {
        jdbcTemplate.execute(
                "TRUNCATE TABLE transactions, node_metrics, rentals, offers, nodes, users "
                        + "RESTART IDENTITY CASCADE");
    }

    @Test
    void registersUserWithNormalizedEmailDefaultZeroCreditBothRolesAndNoHashExposure() throws Exception {
        String payload = objectMapper.writeValueAsString(
                Map.of("email", "  Alice.Dev@Example.COM  ", "password", "S3cureP@ssw0rd!"));

        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.email").value("alice.dev@example.com"))
                .andExpect(jsonPath("$.virtualBalance").value(0))
                .andExpect(jsonPath("$.provider").value(true))
                .andExpect(jsonPath("$.customer").value(true))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertThat(body).doesNotContain("$2a$").doesNotContain("S3cureP@ssw0rd!");

        User persisted = userRepository.findByEmail("alice.dev@example.com").orElseThrow();
        assertThat(persisted.virtualBalance()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(persisted.isProvider()).isTrue();
        assertThat(persisted.isCustomer()).isTrue();
        assertThat(persisted.passwordHash()).startsWith("$2a$");
    }

    @Test
    void rejectsDuplicateEmailWith409Conflict() throws Exception {
        String firstPayload = objectMapper.writeValueAsString(
                Map.of("email", "alice@nodeshare.test", "password", "S3cureP@ssw0rd!"));
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstPayload))
                .andExpect(status().isCreated());

        String duplicatePayload = objectMapper.writeValueAsString(
                Map.of("email", "  ALICE@nodeshare.test ", "password", "AnotherP@ss1!"));
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(duplicatePayload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.path").value("/api/auth/register"))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void rejectsInvalidRegistrationPayloadsIncludingOversizedBcryptUtf8PasswordsWith400() throws Exception {
        String invalidEmail = objectMapper.writeValueAsString(
                Map.of("email", "not-an-email", "password", "ValidPass1!"));
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidEmail))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.email").exists());

        String blankEmail = objectMapper.writeValueAsString(
                Map.of("email", "   ", "password", "ValidPass1!"));
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(blankEmail))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.email").exists());

        String oversizedAscii = objectMapper.writeValueAsString(
                Map.of("email", "bob@nodeshare.test", "password", "a".repeat(73)));
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(oversizedAscii))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").exists());

        // 25 3-byte UTF-8 characters = 75 bytes > 72-byte BCrypt limit, even though char length is 25
        String oversizedMultibyte = objectMapper.writeValueAsString(
                Map.of("email", "bob@nodeshare.test", "password", "\u20ac".repeat(25)));
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(oversizedMultibyte))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").exists());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Malformed request body"));
    }

    @Test
    void logsInRegisteredUserIssuesValidBearerTokenAndRejectsBadCredentialsWithGeneric401() throws Exception {
        String registerPayload = objectMapper.writeValueAsString(
                Map.of("email", "carol@nodeshare.test", "password", "S3cureP@ssw0rd!"));
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isCreated());

        String loginPayload = objectMapper.writeValueAsString(
                Map.of("email", "  CAROL@nodeshare.test ", "password", "S3cureP@ssw0rd!"));
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(86400))
                .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String token = loginJson.get("accessToken").asText();
        AuthenticatedUser principal = tokenProvider.validateAndExtract(token);
        assertThat(principal.email()).isEqualTo("carol@nodeshare.test");
        assertThat(principal.provider()).isTrue();
        assertThat(principal.customer()).isTrue();

        // Protected endpoints reject anonymous calls with 401 and accept valid bearer JWTs past the security filter
        mockMvc.perform(get("/api/authentication-test-missing"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/authentication-test-missing").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());

        String wrongPasswordPayload = objectMapper.writeValueAsString(
                Map.of("email", "carol@nodeshare.test", "password", "WrongPassword!"));
        MvcResult wrongPasswordResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(wrongPasswordPayload))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Invalid email or password"))
                .andReturn();

        String unknownEmailPayload = objectMapper.writeValueAsString(
                Map.of("email", "missing@nodeshare.test", "password", "WrongPassword!"));
        MvcResult unknownEmailResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(unknownEmailPayload))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Invalid email or password"))
                .andReturn();

        JsonNode wrongPasswordJson = objectMapper.readTree(wrongPasswordResult.getResponse().getContentAsString());
        JsonNode unknownEmailJson = objectMapper.readTree(unknownEmailResult.getResponse().getContentAsString());
        assertThat(wrongPasswordJson.get("message")).isEqualTo(unknownEmailJson.get("message"));
    }
}
