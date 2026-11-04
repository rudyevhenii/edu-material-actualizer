package dev.rudyevhenii.edu_material_actualizer.systemone.ai.ollama;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum OllamaModel {
    TEV1("tev1:0.8b"),
    D1("d1:3b"),
    KEV("kev:4b-q4_K_M");

    private final String model;
}
