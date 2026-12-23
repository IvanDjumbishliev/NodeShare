package com.nodeshare.presentation;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nodeshare.application.exception.InvalidCredentialsException;
import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.exception.InsufficientBalanceException;
import com.nodeshare.domain.exception.ResourceNotFoundException;
import com.nodeshare.domain.exception.UnauthorizedOperationException;
import jakarta.servlet.ServletException;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Unit tests for {@link GlobalExceptionHandler} status mapping and response sanitization.
 */
class GlobalExceptionHandlerTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-06-15T12:00:00Z");

    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new TestStubController())
            .setControllerAdvice(new GlobalExceptionHandler(Clock.fixed(FIXED_NOW, ZoneOffset.UTC)))
            .build();

    @Test
    void mapsDomainAndAuthExceptionsToExpectedStatusCodesWithSanitizedBodies() throws Exception {
        mockMvc.perform(get("/stub/validation"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Invalid input value"))
                .andExpect(jsonPath("$.path").value("/stub/validation"));

        mockMvc.perform(get("/stub/unauthorized-credentials"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Invalid email or password"));

        mockMvc.perform(get("/stub/forbidden"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value("User is not allowed to act as a provider"));

        mockMvc.perform(get("/stub/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Offer 99 not found"));

        mockMvc.perform(get("/stub/conflict"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Insufficient balance"));

        assertThrows(ServletException.class, () -> mockMvc.perform(get("/stub/unexpected")));
    }

    @Test
    void preservesStandardMvcResponsesAndInvalidJsonHandling() throws Exception {
        mockMvc.perform(post("/stub/json")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Malformed request body"));

        mockMvc.perform(get("/stub/query")
                        .param("count", "not-a-number")
                        .param("mode", "FAST"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Invalid parameter value"))
                .andExpect(jsonPath("$.fieldErrors.count").value("Invalid value"));

        mockMvc.perform(get("/stub/query")
                        .param("count", "1")
                        .param("mode", "INVALID"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Invalid parameter value"))
                .andExpect(jsonPath("$.fieldErrors.mode").value("Invalid value"));

        mockMvc.perform(get("/stub/query").param("mode", "FAST"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.count").value("Parameter is required"));

        mockMvc.perform(get("/stub/does-not-exist"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/stub/json"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", containsString("POST")));

        mockMvc.perform(post("/stub/json")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("plain text"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void mapsMethodParameterConstraintViolationsToFieldErrors() throws Exception {
        mockMvc.perform(get("/stub/validated/0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.id").exists());

        mockMvc.perform(get("/stub/validated/-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.id").exists());

        mockMvc.perform(get("/stub/validated/1").param("cpu", "-5"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.cpu").exists());
    }

    @Test
    void mapsNoResourceFoundToStructuredNotFound() throws Exception {
        mockMvc.perform(get("/stub/missing-resource"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Resource not found"))
                .andExpect(jsonPath("$.path").value("/stub/missing-resource"))
                .andExpect(jsonPath("$.fieldErrors").isMap())
                .andExpect(jsonPath("$.fieldErrors").isEmpty());
    }

    enum StubMode {
        FAST,
        SAFE
    }

    record StubPayload(String name) {
    }

    @RestController
    static final class TestStubController {

        @GetMapping("/stub/validation")
        void validation() {
            throw new DomainValidationException("Invalid input value");
        }

        @GetMapping("/stub/unauthorized-credentials")
        void credentials() {
            throw new InvalidCredentialsException("Invalid email or password");
        }

        @GetMapping("/stub/forbidden")
        void forbidden() {
            throw new UnauthorizedOperationException("User is not allowed to act as a provider");
        }

        @GetMapping("/stub/not-found")
        void notFound() {
            throw new ResourceNotFoundException("Offer 99 not found");
        }

        @GetMapping("/stub/conflict")
        void conflict() {
            throw new InsufficientBalanceException("Insufficient balance");
        }

        @GetMapping("/stub/unexpected")
        void unexpected() {
            throw new IllegalStateException("internal jdbc sql details that must never leak");
        }

        @GetMapping("/stub/query")
        void query(@RequestParam int count, @RequestParam StubMode mode) {
        }

        @GetMapping("/stub/validated/{id}")
        void validated(@PathVariable @Positive Long id, @RequestParam(defaultValue = "0") @PositiveOrZero int cpu) {
        }

        @GetMapping("/stub/missing-resource")
        void missingResource() throws NoResourceFoundException {
            throw new NoResourceFoundException(HttpMethod.GET, "/missing");
        }

        @PostMapping(value = "/stub/json", consumes = MediaType.APPLICATION_JSON_VALUE)
        void json(@RequestBody StubPayload payload) {
        }
    }
}
