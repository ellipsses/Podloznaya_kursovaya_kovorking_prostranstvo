package com.example.coworking.configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfiguration {

    @Bean
    public OpenAPI coworkingOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Coworking API")
                        .version("1.0")
                        .description("Учёт коворкинга и пользователей. Получите JWT через POST /api/v1/auth/login, "
                                + "затем вставьте значение token в окно Authorize."))
                .components(new Components()
                        .addSecuritySchemes("bearerAuth", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Вставьте значение token из ответа входа. "
                                        + "Префикс Bearer добавляется автоматически.")));
    }
}
