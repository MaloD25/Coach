
package com.malo.coach.catalog.importer;

import com.malo.coach.catalog.organization.RealClub;
import com.malo.coach.catalog.organization.RealClubRepository;
import com.malo.coach.catalog.player.Player;
import com.malo.coach.catalog.player.PlayerRepository;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlayerCatalogImportService {

    private static final String HEADER =
            "source\tsource_player_id\tname\tposition\t"
            + "overall_rating\tnationality\tsecondary_positions\t"
            + "club_source\tclub_source_id";

    private static final Set<String> VALID_POSITIONS = Set.of(
            "G", "DC", "DG", "DD", "DGL", "DDL",
            "MDC", "MC", "MOC", "MG", "MD",
            "AG", "AD", "BU"
    );

    private final PlayerRepository playerRepository;
    private final RealClubRepository realClubRepository;

    public PlayerCatalogImportService(
            PlayerRepository playerRepository,
            RealClubRepository realClubRepository) {

        this.playerRepository = playerRepository;
        this.realClubRepository = realClubRepository;
    }

    public record ImportResult(int imported, int updated) {
    }

    @Transactional
    public ImportResult importPilot() {
        var resource = new ClassPathResource(
                "catalog/players-pilot.tsv"
        );

        try (InputStream input = resource.getInputStream()) {
            return importRows(input);
        } catch (IOException exception) {
            throw new IllegalStateException(
                    "Impossible de lire le catalogue.",
                    exception
            );
        }
    }

    ImportResult importRows(InputStream input) {

        int imported = 0;
        int updated = 0;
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
                            header.replace("\uFEFF", "")
                    )) {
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

                if (columns.length != 9) {
                    throw new IllegalArgumentException(
                            "Nombre de colonnes invalide, ligne "
                                    + lineNumber
                    );
                }

                String source = columns[0].trim();
                String externalId = columns[1].trim();
                String name = columns[2].trim();
                String position = columns[3].trim();
                String nationality = columns[5].trim();
                String clubSource = columns[7].trim();
                String clubExternalId = columns[8].trim();

                // Validation des données obligatoires.
                if (source.isBlank()
                        || externalId.isBlank()
                        || name.isBlank()
                        || nationality.isBlank()
                        || clubSource.isBlank()
                        || clubExternalId.isBlank()
                        || source.length() > 40
                        || externalId.length() > 120
                        || name.length() > 100
                        || nationality.length() > 100
                        || clubSource.length() > 40
                        || clubExternalId.length() > 120
                        || !VALID_POSITIONS.contains(position)) {

                    throw new IllegalArgumentException(
                            "Données invalides, ligne " + lineNumber
                    );
                }

                // Validation de la note Coach.
                int rating;

                try {
                    rating = Integer.parseInt(
                            columns[4].trim()
                    );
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

                // Validation des postes secondaires.
                Set<String> secondaryPositions = new HashSet<>();

                String secondaryRaw = columns[6].trim();

                if (!secondaryRaw.isEmpty()) {
                    for (String value : secondaryRaw.split(";", -1)) {

                        String secondary = value.trim();

                        if (!VALID_POSITIONS.contains(secondary)
                                || secondary.equals(position)
                                || !secondaryPositions.add(secondary)) {

                            throw new IllegalArgumentException(
                                    "Poste secondaire invalide, ligne "
                                            + lineNumber
                            );
                        }
                    }
                }

                // Vérifier les doublons dans le fichier TSV.
                String key = source + ":" + externalId;

                if (!identifiers.add(key)) {
                    throw new IllegalArgumentException(
                            "Identifiant répété dans le fichier : " + key
                    );
                }

                // Retrouver le club réel en base.
                RealClub realClub = realClubRepository
                        .findBySourceAndSourceClubId(
                                clubSource,
                                clubExternalId
                        )
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Club réel introuvable : "
                                        + clubSource
                                        + ":"
                                        + clubExternalId
                        ));

                // Rechercher un éventuel joueur existant.
                Optional<Player> existing = playerRepository
                        .findBySourceAndSourcePlayerId(
                                source,
                                externalId
                        );

                Player player;

                if (existing.isPresent()) {
                    player = existing.get();
                    updated++;
                } else {
                    player = new Player(
                            name,
                            position,
                            (short) rating,
                            source,
                            externalId
                    );
                    imported++;
                }

                // Actualiser les informations du joueur.
                player.updateFromCatalog(
                        name,
                        position,
                        (short) rating,
                        nationality,
                        secondaryPositions
                );

                // Associer le joueur à son club réel.
                player.assignRealClub(realClub);

                // Enregistrer ou mettre à jour en base.
                playerRepository.save(player);
            }

            return new ImportResult(imported, updated);

        } catch (IOException exception) {
            throw new UncheckedIOException(
                    "Erreur de lecture du catalogue.",
                    exception
            );
        }
    }
}
