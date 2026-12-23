package com.saba.api.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI sabaOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Saba API")
                        .description("Restaurant table-side ordering API")
                        .version("v1"));
    }
}
