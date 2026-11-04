package dev.rudyevhenii.edu_material_actualizer.systemone.config;

import dev.rudyevhenii.edu_material_actualizer.systemone.ai.ollama.properties.OllamaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class SystemOneRestClientConfig {

    @Bean
    public RestClient ollamaRestClient(RestClient.Builder restClientBuilder, OllamaProperties ollamaProperties) {
        return restClientBuilder
                .baseUrl(ollamaProperties.baseUrl())
                .build();
    }
}
