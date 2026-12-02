package com.malo.coach.club;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.List;
import java.util.Optional;

final class KitCatalog {
    static final String STARTER = "classique";
    private static final List<Model> MODELS = List.of(
            new Model(1, STARTER, "Classique", 0),
            new Model(2, "rayures", "Rayures", 2_500),
            new Model(3, "diagonale", "Diagonale", 5_000));

    private KitCatalog() {
    }

    static List<Model> models() {
        return MODELS;
    }

    static Optional<Model> find(String id) {
        return MODELS.stream().filter(model -> model.id().equals(id)).findFirst();
    }

    record Model(@JsonIgnore long purchaseSourceId, String id, String name, long price) {
    }
}
