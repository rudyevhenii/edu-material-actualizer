package dev.rudyevhenii.edu_material_actualizer.systemone.service;

import dev.rudyevhenii.edu_material_actualizer.systemone.integration.dto.Request;
import dev.rudyevhenii.edu_material_actualizer.systemone.integration.dto.Response;
import io.micrometer.core.annotation.Timed;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
@RequiredArgsConstructor
public class SystemOneExecutionService {

    private final RestClient ollamaRestClint;

    @Timed(value = "system_one.block.duration", histogram = true)
    public Response executeCall(String endpoint, Request request) {
        return ollamaRestClint.post()
                .uri(endpoint)
                .body(request)
                .retrieve()
                .body(Response.class);
    }
}
