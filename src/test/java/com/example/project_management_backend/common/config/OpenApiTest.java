package com.example.project_management_backend.common.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

@SpringBootTest
@AutoConfigureMockMvc
class OpenApiTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    /** Fails when a new endpoint is added without a summary, so the Swagger page stays complete. */
    @Test
    void everyEndpointIsDocumented() throws Exception {
        JsonNode api = json.readTree(mvc.perform(MockMvcRequestBuilders.get("/v3/api-docs"))
                .andReturn().getResponse().getContentAsString());

        assertThat(api.at("/info/title").asText()).isEqualTo("Project Management API");
        assertThat(api.path("components").path("schemas").has("ApiResponseVoid")).isTrue();
        assertThat(api.path("paths")).isNotEmpty();
        api.path("paths").fields().forEachRemaining(path -> path.getValue().fields().forEachRemaining(operation -> {
            String name = operation.getKey() + " " + path.getKey();
            assertThat(operation.getValue().path("summary").asText()).as(name).isNotBlank();
            assertThat(operation.getValue().path("responses").size()).as(name).isGreaterThan(1);
        }));
    }
}
