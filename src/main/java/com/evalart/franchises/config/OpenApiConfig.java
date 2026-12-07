package com.evalart.franchises.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.tags.Tag;
import java.util.List;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    private static final String UNKNOWN_VERSION = "dev";

    @Bean
    OpenAPI franchisesOpenApi(ObjectProvider<BuildProperties> buildProperties) {
        String version = buildProperties.stream().findFirst().map(BuildProperties::getVersion).orElse(UNKNOWN_VERSION);
        return new OpenAPI()
                .info(new Info()
                        .title("Franchises API")
                        .version(version)
                        .description("""
                                Reactive REST API to manage franchises, their branches and the products sold at each branch.
                                Every route set is available in Spanish (/api/v1/es/...) and English (/api/v1/en/...). \
                                Names are stored per language (es_name required, en_name optional) and responses resolve \
                                `name` in the request language, falling back to Spanish.""")
                        .contact(new Contact().name("Sebastian Morales").url("https://github.com/sebasmd-projects/evalart-backend")))
                .tags(List.of(
                        new Tag().name("Franchises").description("Franchise management"),
                        new Tag().name("Branches").description("Branch management"),
                        new Tag().name("Products").description("Product and stock management"),
                        new Tag().name("Events").description("Realtime change notifications over Server-Sent Events")));
    }

    @Bean
    GroupedOpenApi spanishApi() {
        return GroupedOpenApi.builder().group("es").displayName("Español").pathsToMatch("/api/v1/es/**").build();
    }

    @Bean
    GroupedOpenApi englishApi() {
        return GroupedOpenApi.builder().group("en").displayName("English").pathsToMatch("/api/v1/en/**").build();
    }
}
