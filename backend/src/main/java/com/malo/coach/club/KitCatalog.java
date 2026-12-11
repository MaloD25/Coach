package com.malo.coach.club;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.List;
import java.util.Optional;

final class KitCatalog {
    static final String STARTER = "classique";
    private static final List<Model> MODELS = List.of(
            new Model(1, STARTER, "Classique", 2_500),
            new Model(2, "rayures", "Rayures", 2_500),
            new Model(3, "diagonale", "Diagonale", 2_500),
            new Model(4, "bande-laterale", "Bande latérale", 3_000),
            new Model(5, "bicolore", "Bicolore", 3_000),
            new Model(6, "bandes-horizontales", "Bandes horizontales", 3_500),
            new Model(7, "bande-centrale", "Bande centrale", 4_000),
            new Model(8, "chevron", "Chevron", 5_000),
            new Model(9, "epaules-contrastees", "Épaules contrastées", 6_000),
            new Model(10, "damier", "Damier", 7_500));

    private KitCatalog() {
    }

    static List<Model> models() {
        return MODELS;
    }

    static boolean isStarter(String id) {
        return STARTER.equals(id) || "rayures".equals(id) || "diagonale".equals(id);
    }

    static Optional<Model> find(String id) {
        return MODELS.stream().filter(model -> model.id().equals(id)).findFirst();
    }

    record Model(@JsonIgnore long purchaseSourceId, String id, String name, long price) {
    }
}
