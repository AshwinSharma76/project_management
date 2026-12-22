package com.example.project_management_backend.common;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponses;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Swagger UI: /swagger-ui.html, raw document: /v3/api-docs. */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI openApi() {
        return new OpenAPI().components(new Components()).info(new Info()
                .title("Project Management API")
                .version("v1")
                .description("Every response has the same fields: success, message, data, errors, requestId, timestamp."));
    }

    /** Documents the errors every endpoint shares, so controllers do not have to repeat them. */
    @Bean
    OpenApiCustomizer commonErrorResponses() {
        return api -> api.getPaths().forEach((path, item) ->
                item.readOperations().forEach(operation -> {
                    if (path.equals(HeartbeatController.PATH)) {
                        addError(operation.getResponses(), "503", "Database is not reachable");
                    } else {
                        addErrors(operation, path.contains("{"));
                    }
                }));
    }

    private static void addErrors(Operation operation, boolean hasPathVariable) {
        ApiResponses responses = operation.getResponses();
        if (hasPathVariable || operation.getRequestBody() != null) {
            addError(responses, "400", "Invalid input");
        }
        addError(responses, "403", "Missing permission, or the target is not below your authority level");
        if (hasPathVariable) {
            addError(responses, "404", "Not found");
        }
        addError(responses, "500", "Unexpected error; quote the requestId when reporting it");
    }

    private static void addError(ApiResponses responses, String status, String description) {
        Schema<?> schema = new Schema<>().$ref("#/components/schemas/ApiResponseVoid");
        responses.addApiResponse(status, new io.swagger.v3.oas.models.responses.ApiResponse()
                .description(description)
                .content(new Content().addMediaType("application/json", new MediaType().schema(schema))));
    }
}
