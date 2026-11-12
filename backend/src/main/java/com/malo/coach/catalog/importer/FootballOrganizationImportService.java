
package com.malo.coach.catalog.importer;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.malo.coach.catalog.organization.League;
import com.malo.coach.catalog.organization.LeagueRepository;
import com.malo.coach.catalog.organization.RealClub;
import com.malo.coach.catalog.organization.RealClubRepository;

@Service
public class FootballOrganizationImportService {

    private static final String LEAGUES_HEADER =
            "source\tsource_league_id\tname\tcountry\tdivision_level";

    private static final String CLUBS_HEADER =
            "source\tsource_club_id\tname\tleague_source\tleague_source_id";

    private final LeagueRepository leagueRepository;
    private final RealClubRepository clubRepository;

    public FootballOrganizationImportService(
            LeagueRepository leagueRepository,
            RealClubRepository clubRepository) {

        this.leagueRepository = leagueRepository;
        this.clubRepository = clubRepository;
    }

    public record ImportResult(
            int leaguesCreated,
            int leaguesUpdated,
            int clubsCreated,
            int clubsUpdated
    ) {}

    @Transactional
    public ImportResult importPilot() {
        try (
                InputStream leagues = new ClassPathResource(
                        "catalog/leagues-pilot.tsv"
                ).getInputStream();

                InputStream clubs = new ClassPathResource(
                        "catalog/clubs-pilot.tsv"
                ).getInputStream()
        ) {
            return importRows(leagues, clubs);

        } catch (IOException exception) {
            throw new IllegalStateException(
                    "Impossible de lire les catalogues.",
                    exception
            );
        }
    }

    private ImportResult importRows(
            InputStream leaguesInput,
            InputStream clubsInput) {

        List<String[]> leagueRows = readRows(
                leaguesInput, LEAGUES_HEADER
        );

        List<String[]> clubRows = readRows(
                clubsInput, CLUBS_HEADER
        );

        // Valider toutes les données avant d'écrire en base.
        Set<String> leagueKeys = new HashSet<>();

        for (String[] row : leagueRows) {
            validateLengths(row, 40, 120, 100, 100, 5);

            short level;
            try {
                level = Short.parseShort(row[4]);
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException(
                        "Division invalide : " + row[4],
                        exception
                );
            }

            if (level != 1) {
                throw new IllegalArgumentException(
                        "Seules les premières divisions sont autorisées."
                );
            }

            leagueKeys.add(key(row[0], row[1]));
        }

        for (String[] row : clubRows) {
            validateLengths(row, 40, 120, 100, 40, 120);

            if (!leagueKeys.contains(key(row[3], row[4]))) {
                throw new IllegalArgumentException(
                        "Championnat introuvable pour " + row[2]
                );
            }
        }

        int leaguesCreated = 0;
        int leaguesUpdated = 0;
        int clubsCreated = 0;
        int clubsUpdated = 0;

        Map<String, League> importedLeagues = new HashMap<>();

        // Importer d'abord les championnats.
        for (String[] row : leagueRows) {
            String source = row[0];
            String externalId = row[1];
            String name = row[2];
            String country = row[3];
            short level = Short.parseShort(row[4]);

            var existing = leagueRepository
                    .findBySourceAndSourceLeagueId(source, externalId);

            League league;

            if (existing.isPresent()) {
                league = existing.get();
                league.updateFromCatalog(name, country, level);
                leaguesUpdated++;
            } else {
                league = new League(
                        name, country, level, source, externalId
                );
                leaguesCreated++;
            }

            league = leagueRepository.save(league);
            importedLeagues.put(key(source, externalId), league);
        }

        // Importer ensuite les clubs et leurs championnats.
        for (String[] row : clubRows) {
            String source = row[0];
            String externalId = row[1];
            String name = row[2];

            League league = importedLeagues.get(
                    key(row[3], row[4])
            );

            var existing = clubRepository
                    .findBySourceAndSourceClubId(source, externalId);

            RealClub club;

            if (existing.isPresent()) {
                club = existing.get();
                club.updateFromCatalog(name, league);
                clubsUpdated++;
            } else {
                club = new RealClub(
                        name, league, source, externalId
                );
                clubsCreated++;
            }

            clubRepository.save(club);
        }

        return new ImportResult(
                leaguesCreated, leaguesUpdated,
                clubsCreated, clubsUpdated
        );
    }

    private List<String[]> readRows(
            InputStream input, String expectedHeader) {

        List<String[]> rows = new ArrayList<>();
        Set<String> identifiers = new HashSet<>();

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(
                        input, StandardCharsets.UTF_8
                ))) {

            String header = reader.readLine();

            if (header == null
                    || !expectedHeader.equals(
                            header.replace("\uFEFF", "")
                    )) {
                throw new IllegalArgumentException(
                        "En-tête TSV invalide."
                );
            }

            String line;
            int lineNumber = 1;

            while ((line = reader.readLine()) != null) {
                lineNumber++;

                if (line.isBlank()) {
                    continue;
                }

                String[] columns = line.split("\t", -1);

                if (columns.length != 5) {
                    throw new IllegalArgumentException(
                            "Colonnes invalides, ligne " + lineNumber
                    );
                }

                for (int i = 0; i < columns.length; i++) {
                    columns[i] = columns[i].trim();

                    if (columns[i].isEmpty()) {
                        throw new IllegalArgumentException(
                                "Valeur vide, ligne " + lineNumber
                        );
                    }
                }

                if (!identifiers.add(
                        key(columns[0], columns[1])
                )) {
                    throw new IllegalArgumentException(
                            "Identifiant répété, ligne " + lineNumber
                    );
                }

                rows.add(columns);
            }

            return rows;

        } catch (IOException exception) {
            throw new UncheckedIOException(
                    "Erreur de lecture TSV.",
                    exception
            );
        }
    }

    private void validateLengths(
            String[] row, int... maximumLengths) {

        for (int i = 0; i < row.length; i++) {
            if (row[i].length() > maximumLengths[i]) {
                throw new IllegalArgumentException(
                        "Valeur trop longue : " + row[i]
                );
            }
        }
    }

    private String key(String source, String externalId) {
        return source + ":" + externalId;
    }
}
