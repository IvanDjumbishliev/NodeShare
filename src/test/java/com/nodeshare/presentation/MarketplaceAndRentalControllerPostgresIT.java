package com.nodeshare.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * End-to-end HTTP integration tests across node registration, offer publishing/updating,
 * CHEAPEST and BEST_FIT recommendation, rental reservation, ownership guards, and termination.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "nodeshare.billing.signup-credit=100.00")
@Testcontainers
class MarketplaceAndRentalControllerPostgresIT {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"));

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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
    void rejectsAnonymousRequestsOnProtectedEndpointsWhileKeepingOfferBrowsePublic() throws Exception {
        mockMvc.perform(get("/api/nodes"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/nodes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cpuUnits\":4,\"ramMb\":4096,\"diskGb\":50}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/offers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":1,\"serviceType\":\"CONTAINER\",\"hourlyRate\":2.0,"
                                + "\"maxCpu\":2,\"maxRamMb\":2048,\"maxDiskGb\":20}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/rentals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"strategy\":\"CHEAPEST\",\"serviceType\":\"CONTAINER\","
                                + "\"cpu\":1,\"ramMb\":1024,\"diskGb\":10,\"durationMinutes\":30}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/rentals"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/offers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void recommendsCheapestAndBestFitOffersOverHttpAndReturns409WhenNoOfferFits() throws Exception {
        String providerAuth = registerAndLogin("provider-rec@nodeshare.test");

        long largeNodeId = registerNode(providerAuth, 8, 16384, 200);
        long tightNodeId = registerNode(providerAuth, 2, 2048, 20);

        long cheaperOfferId = publishOffer(providerAuth, largeNodeId, "CONTAINER", "1.50", 4, 4096, 40);
        long exactFitOfferId = publishOffer(providerAuth, tightNodeId, "CONTAINER", "3.00", 2, 2048, 20);

        mockMvc.perform(get("/api/offers")
                        .param("serviceType", "CONTAINER")
                        .param("cpu", "2")
                        .param("ramMb", "2048")
                        .param("diskGb", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(get("/api/offers/recommendation")
                        .param("serviceType", "CONTAINER")
                        .param("strategy", "CHEAPEST")
                        .param("cpu", "2")
                        .param("ramMb", "2048")
                        .param("diskGb", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(cheaperOfferId))
                .andExpect(jsonPath("$.nodeId").value(largeNodeId));

        mockMvc.perform(get("/api/offers/recommendation")
                        .param("serviceType", "CONTAINER")
                        .param("strategy", "BEST_FIT")
                        .param("cpu", "2")
                        .param("ramMb", "2048")
                        .param("diskGb", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(exactFitOfferId))
                .andExpect(jsonPath("$.nodeId").value(tightNodeId));

        mockMvc.perform(get("/api/offers/recommendation")
                        .param("serviceType", "CONTAINER")
                        .param("strategy", "BEST_FIT")
                        .param("cpu", "2")
                        .param("ramMb", "2048")
                        .param("diskGb", "20")
                        .param("maxHourlyRate", "2.00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(cheaperOfferId));

        mockMvc.perform(get("/api/offers/recommendation")
                        .param("serviceType", "CONTAINER")
                        .param("strategy", "BEST_FIT")
                        .param("cpu", "64")
                        .param("ramMb", "65536")
                        .param("diskGb", "1000"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void executesFullBestFitRentalLifecycleEnforcingOwnershipAndValidationGuards() throws Exception {
        String providerAuth = registerAndLogin("provider-e2e@nodeshare.test");
        String customerAuth = registerAndLogin("customer-e2e@nodeshare.test");
        String outsiderAuth = registerAndLogin("outsider-e2e@nodeshare.test");

        long largeNodeId = registerNode(providerAuth, 8, 16384, 200);
        long tightNodeId = registerNode(providerAuth, 2, 2048, 20);

        long cheaperOfferId = publishOffer(providerAuth, largeNodeId, "CONTAINER", "1.50", 4, 4096, 40);
        long exactFitOfferId = publishOffer(providerAuth, tightNodeId, "CONTAINER", "3.00", 2, 2048, 20);
        assertThat(cheaperOfferId).isNotEqualTo(exactFitOfferId);

        mockMvc.perform(patch("/api/offers/" + exactFitOfferId)
                        .header("Authorization", outsiderAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("hourlyRate", new BigDecimal("2.80")))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(patch("/api/offers/" + exactFitOfferId)
                        .header("Authorization", providerAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("hourlyRate", new BigDecimal("2.80")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hourlyRate").value(2.8));

        Map<String, Object> ambiguousPayload = new LinkedHashMap<>();
        ambiguousPayload.put("offerId", exactFitOfferId);
        ambiguousPayload.put("strategy", "BEST_FIT");
        ambiguousPayload.put("serviceType", "CONTAINER");
        ambiguousPayload.put("cpu", 2);
        ambiguousPayload.put("ramMb", 2048);
        ambiguousPayload.put("diskGb", 20);
        ambiguousPayload.put("durationMinutes", 60);
        mockMvc.perform(post("/api/rentals")
                        .header("Authorization", customerAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ambiguousPayload)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        Map<String, Object> reservePayload = new LinkedHashMap<>();
        reservePayload.put("strategy", "BEST_FIT");
        reservePayload.put("serviceType", "CONTAINER");
        reservePayload.put("cpu", 2);
        reservePayload.put("ramMb", 2048);
        reservePayload.put("diskGb", 20);
        reservePayload.put("durationMinutes", 60);
        MvcResult rentalCreated = mockMvc.perform(post("/api/rentals")
                        .header("Authorization", customerAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reservePayload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.offerId").value(exactFitOfferId))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.charge").value(2.8))
                .andExpect(jsonPath("$.instanceRef").isNotEmpty())
                .andExpect(jsonPath("$.releasedAt").isEmpty())
                .andReturn();

        long rentalId = objectMapper.readTree(rentalCreated.getResponse().getContentAsString())
                .get("id").asLong();

        JsonNode nodesWhileActive = listOwnedNodes(providerAuth);
        JsonNode tightWhileActive = findNodeById(nodesWhileActive, tightNodeId);
        assertThat(tightWhileActive.path("availableCapacity").path("cpu").asInt()).isZero();
        assertThat(tightWhileActive.path("availableCapacity").path("ramMb").asInt()).isZero();
        assertThat(tightWhileActive.path("availableCapacity").path("diskGb").asInt()).isZero();

        mockMvc.perform(patch("/api/nodes/" + tightNodeId)
                        .header("Authorization", outsiderAuth)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"OFFLINE\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/nodes/" + tightNodeId)
                        .header("Authorization", providerAuth)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"cpuUnits\":1}"))
                .andExpect(status().isConflict());
        mockMvc.perform(patch("/api/nodes/" + tightNodeId)
                        .header("Authorization", providerAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cpuUnits\":4,\"diskGb\":40,\"ramMb\":4096,\"status\":\"OFFLINE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OFFLINE"))
                .andExpect(jsonPath("$.capacity.cpu").value(4))
                .andExpect(jsonPath("$.capacity.ramMb").value(4096));
        reservePayload.remove("strategy");
        reservePayload.put("offerId", exactFitOfferId);
        reservePayload.put("cpu", 1);
        reservePayload.put("ramMb", 1024);
        reservePayload.put("diskGb", 10);
        mockMvc.perform(post("/api/rentals").header("Authorization", customerAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reservePayload)))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/rentals").header("Authorization", customerAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(rentalId))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"));

        mockMvc.perform(get("/api/rentals").header("Authorization", outsiderAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(post("/api/rentals/" + rentalId + "/terminate")
                        .header("Authorization", outsiderAuth))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(post("/api/rentals/" + rentalId + "/terminate")
                        .header("Authorization", customerAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(rentalId))
                .andExpect(jsonPath("$.status").value("TERMINATED"))
                .andExpect(jsonPath("$.releasedAt").isNotEmpty());

        JsonNode nodesAfterTerminate = listOwnedNodes(providerAuth);
        JsonNode tightAfterTerminate = findNodeById(nodesAfterTerminate, tightNodeId);
        assertThat(tightAfterTerminate.path("availableCapacity").path("cpu").asInt()).isEqualTo(4);
        assertThat(tightAfterTerminate.path("availableCapacity").path("ramMb").asInt()).isEqualTo(4096);
        assertThat(tightAfterTerminate.path("availableCapacity").path("diskGb").asInt()).isEqualTo(40);
    }

    @Test
    void returns404NotFoundWithStructuredErrorForMissingNodesOffersAndRentals() throws Exception {
        String auth = registerAndLogin("user-404@nodeshare.test");

        expectNotFound(patch("/api/nodes/99999"), auth, "/api/nodes/99999", "{\"status\":\"OFFLINE\"}");
        expectNotFound(patch("/api/offers/99999"), auth, "/api/offers/99999", "{\"enabled\":false}");
        expectNotFound(post("/api/rentals"), auth, "/api/rentals",
                "{\"offerId\":99999,\"serviceType\":\"CONTAINER\",\"cpu\":1,\"ramMb\":512,"
                        + "\"diskGb\":5,\"durationMinutes\":30}");
        expectNotFound(post("/api/rentals/99999/terminate"), auth, "/api/rentals/99999/terminate", null);
    }

    @Test
    void returns400BadRequestWithFieldErrorsForInvalidDtosPathVariablesAndQueryParameters() throws Exception {
        String auth = registerAndLogin("user-400@nodeshare.test");

        mockMvc.perform(post("/api/nodes")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cpuUnits\":-1,\"diskGb\":10}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.cpuUnits").exists())
                .andExpect(jsonPath("$.fieldErrors.ramMb").exists());

        mockMvc.perform(post("/api/offers")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":0,\"hourlyRate\":-1.00,\"maxCpu\":1,"
                                + "\"maxRamMb\":512,\"maxDiskGb\":5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.nodeId").exists())
                .andExpect(jsonPath("$.fieldErrors.hourlyRate").exists())
                .andExpect(jsonPath("$.fieldErrors.serviceType").exists());

        mockMvc.perform(post("/api/rentals")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"strategy\":\"CHEAPEST\",\"serviceType\":\"CONTAINER\",\"cpu\":-1,"
                                + "\"ramMb\":512,\"diskGb\":5,\"durationMinutes\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.cpu").exists())
                .andExpect(jsonPath("$.fieldErrors.durationMinutes").exists());

        mockMvc.perform(patch("/api/nodes/0")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"OFFLINE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.id").exists());

        mockMvc.perform(patch("/api/offers/-1")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.id").exists());

        mockMvc.perform(post("/api/rentals/0/terminate").header("Authorization", auth))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.id").exists());

        mockMvc.perform(get("/api/offers").param("cpu", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.cpu").exists());

        mockMvc.perform(get("/api/offers").param("serviceType", "INVALID_TYPE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.serviceType").exists());

        mockMvc.perform(get("/api/offers/recommendation"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.serviceType").exists());
    }

    @Test
    void returns401ForTamperedBearerTokenAnd409ForInsufficientBalanceWithoutSideEffects() throws Exception {
        String tampered = "Bearer tampered.jwt.token";
        mockMvc.perform(get("/api/nodes").header("Authorization", tampered))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/rentals")
                        .header("Authorization", tampered)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"offerId\":1,\"serviceType\":\"CONTAINER\",\"cpu\":1,\"ramMb\":512,"
                                + "\"diskGb\":5,\"durationMinutes\":30}"))
                .andExpect(status().isUnauthorized());

        String providerAuth = registerAndLogin("provider-409@nodeshare.test");
        String customerAuth = registerAndLogin("customer-409@nodeshare.test");
        long nodeId = registerNode(providerAuth, 4, 4096, 40);
        long offerId = publishOffer(providerAuth, nodeId, "CONTAINER", "80.00", 4, 4096, 40);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("offerId", offerId);
        payload.put("serviceType", "CONTAINER");
        payload.put("cpu", 2);
        payload.put("ramMb", 2048);
        payload.put("diskGb", 20);
        payload.put("durationMinutes", 120);
        mockMvc.perform(post("/api/rentals")
                        .header("Authorization", customerAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"));

        mockMvc.perform(get("/api/rentals").header("Authorization", customerAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        JsonNode node = findNodeById(listOwnedNodes(providerAuth), nodeId);
        assertThat(node.path("availableCapacity").path("cpu").asInt()).isEqualTo(4);
        assertThat(node.path("availableCapacity").path("ramMb").asInt()).isEqualTo(4096);
        assertThat(node.path("availableCapacity").path("diskGb").asInt()).isEqualTo(40);
    }

    private void expectNotFound(
            MockHttpServletRequestBuilder request, String auth, String path, String body) throws Exception {
        request.header("Authorization", auth);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        mockMvc.perform(request)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.path").value(path))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    private String registerAndLogin(String email) throws Exception {
        String credentials = objectMapper.writeValueAsString(
                Map.of("email", email, "password", "S3cureP@ssw0rd!"));
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(credentials))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.virtualBalance").value(100.0));

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(credentials))
                .andExpect(status().isOk())
                .andReturn();
        String token = objectMapper.readTree(loginResult.getResponse().getContentAsString())
                .get("accessToken").asText();
        return "Bearer " + token;
    }

    private long registerNode(String bearerAuth, int cpuUnits, int ramMb, int diskGb) throws Exception {
        String body = objectMapper.writeValueAsString(
                Map.of("cpuUnits", cpuUnits, "ramMb", ramMb, "diskGb", diskGb));
        MvcResult result = mockMvc.perform(post("/api/nodes")
                        .header("Authorization", bearerAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ONLINE"))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private long publishOffer(
            String bearerAuth,
            long nodeId,
            String serviceType,
            String hourlyRate,
            int maxCpu,
            int maxRamMb,
            int maxDiskGb) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("nodeId", nodeId);
        payload.put("serviceType", serviceType);
        payload.put("hourlyRate", new BigDecimal(hourlyRate));
        payload.put("maxCpu", maxCpu);
        payload.put("maxRamMb", maxRamMb);
        payload.put("maxDiskGb", maxDiskGb);

        MvcResult result = mockMvc.perform(post("/api/offers")
                        .header("Authorization", bearerAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.enabled").value(true))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private JsonNode listOwnedNodes(String bearerAuth) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/nodes").header("Authorization", bearerAuth))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode findNodeById(JsonNode nodesArray, long nodeId) {
        for (JsonNode node : nodesArray) {
            if (node.get("id").asLong() == nodeId) {
                return node;
            }
        }
        throw new AssertionError("Node " + nodeId + " not found in " + nodesArray);
    }
}
