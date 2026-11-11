
package com.malo.coach.player;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlayerCatalogImportService {

    private static final String HEADER =
            "source\tsource_player_id\tname\tposition\toverall_rating";

    private static final Set<String> VALID_POSITIONS = Set.of(
            "G", "DC", "DG", "DD", "DGL", "DDL",
            "MDC", "MC", "MOC", "MG", "MD",
            "AG", "AD", "BU"
    );

    private final PlayerRepository playerRepository;

    public PlayerCatalogImportService(
            PlayerRepository playerRepository) {
        this.playerRepository = playerRepository;
    }

    public record ImportResult(
            int imported,
            int alreadyPresent
    ) {}

    @Transactional
    public ImportResult importPilot() {
        var resource = new ClassPathResource(
                "catalog/players-pilot.tsv"
        );

        try (InputStream input = resource.getInputStream()) {
            return importRows(input);
        } catch (IOException exception) {
            throw new IllegalStateException(
                    "Impossible de lire le catalogue pilote.",
                    exception
            );
        }
    }

    // Accessible aux tests du même package.
    ImportResult importRows(InputStream input) {
        int imported = 0;
        int alreadyPresent = 0;
        int lineNumber = 1;

        Set<String> identifiers = new HashSet<>();

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(
                        input,
                        StandardCharsets.UTF_8
                ))) {

            String header = reader.readLine();

            if (header == null
                    || !HEADER.equals(
                            header.replace("\uFEFF", ""))) {
                throw new IllegalArgumentException(
                        "En-tête du catalogue invalide."
                );
            }

            String line;

            while ((line = reader.readLine()) != null) {
                lineNumber++;

                if (line.isBlank()) {
                    continue;
                }

                String[] columns = line.split("\t", -1);

                if (columns.length != 5) {
                    throw new IllegalArgumentException(
                            "Nombre de colonnes invalide, ligne "
                                    + lineNumber
                    );
                }

                String source = columns[0].trim();
                String externalId = columns[1].trim();
                String name = columns[2].trim();
                String position = columns[3].trim();

                if (source.isBlank()
                        || externalId.isBlank()
                        || name.isBlank()
                        || source.length() > 40
                        || externalId.length() > 120
                        || name.length() > 100
                        || !VALID_POSITIONS.contains(position)) {
                    throw new IllegalArgumentException(
                            "Données invalides, ligne " + lineNumber
                    );
                }

                int rating;

                try {
                    rating = Integer.parseInt(columns[4].trim());
                } catch (NumberFormatException exception) {
                    throw new IllegalArgumentException(
                            "Note invalide, ligne " + lineNumber,
                            exception
                    );
                }

                if (rating < 0 || rating > 100) {
                    throw new IllegalArgumentException(
                            "Note hors limites, ligne " + lineNumber
                    );
                }

                String key = source + ":" + externalId;

                if (!identifiers.add(key)) {
                    throw new IllegalArgumentException(
                            "Identifiant répété dans le fichier : " + key
                    );
                }

                boolean exists = playerRepository
                        .findBySourceAndSourcePlayerId(
                                source, externalId
                        )
                        .isPresent();

                if (exists) {
                    alreadyPresent++;
                    continue;
                }

                Player player = new Player(
                        name,
                        position,
                        (short) rating,
                        source,
                        externalId
                );

                playerRepository.save(player);
                imported++;
            }

            return new ImportResult(imported, alreadyPresent);

        } catch (IOException exception) {
            throw new UncheckedIOException(
                    "Erreur de lecture du catalogue.",
                    exception
            );
        }
    }
}
