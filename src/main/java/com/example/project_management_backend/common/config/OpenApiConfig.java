package com.example.project_management_backend.common.config;

import com.example.project_management_backend.feature.heartbeat.controller.HeartbeatController;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.util.List;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Swagger UI: /swagger-ui.html, raw document: /v3/api-docs. */
@Configuration
public class OpenApiConfig {

    private static final String BEARER = "Access token";
    private static final List<String> PUBLIC_PATHS = List.of(SecurityConfig.PUBLIC_API);

    @Bean
    OpenAPI openApi() {
        SecurityScheme bearer = new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT");
        return new OpenAPI()
                .components(new Components().addSecuritySchemes(BEARER, bearer))
                .addSecurityItem(new SecurityRequirement().addList(BEARER))
                .info(new Info()
                        .title("Project Management API")
                        .version("v1")
                        .description("Call the login API, copy accessToken, click Authorize and paste it. "
                                + "Every response has the same fields: "
                                + "success, message, data, errors, requestId, timestamp."));
    }

    /** Documents the errors every endpoint shares, so controllers do not have to repeat them. */
    @Bean
    OpenApiCustomizer commonErrorResponses() {
        return api -> api.getPaths().forEach((path, item) ->
                item.readOperations().forEach(operation -> addErrors(path, operation)));
    }

    private static void addErrors(String path, Operation operation) {
        ApiResponses responses = operation.getResponses();
        boolean hasPathVariable = path.contains("{");
        if (path.equals(HeartbeatController.PATH)) {
            addError(responses, "503", "Database is not reachable");
        } else {
            if (operation.getParameters() != null || operation.getRequestBody() != null) {
                addError(responses, "400", "Invalid input");
            }
            addError(responses, "401", "Not logged in, or the login or token is not valid");
            addError(responses, "403", "Missing permission, target not below your authority level, or account deactivated");
            if (hasPathVariable) {
                addError(responses, "404", "Not found");
            }
            addError(responses, "429", "Too many requests; the Retry-After header says how many seconds to wait");
            addError(responses, "500", "Unexpected error; quote the requestId when reporting it");
            addError(responses, "503", "Database or email is not available right now; see the Retry-After header");
        }
        if (PUBLIC_PATHS.contains(path)) {
            operation.setSecurity(List.of());
        }
    }

    private static void addError(ApiResponses responses, String status, String description) {
        Schema<?> schema = new Schema<>().$ref("#/components/schemas/ApiResponseVoid");
        responses.addApiResponse(status, new io.swagger.v3.oas.models.responses.ApiResponse()
                .description(description)
                .content(new Content().addMediaType("application/json", new MediaType().schema(schema))));
    }
}
