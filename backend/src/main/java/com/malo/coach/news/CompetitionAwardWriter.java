package com.malo.coach.news;

import java.time.LocalDate;
import java.util.List;

import com.malo.coach.news.ClubNewsRepository.Category;
import com.malo.coach.news.ClubNewsRepository.NewArticle;
import static com.malo.coach.news.SportsFrench.*;

public final class CompetitionAwardWriter {
    private CompetitionAwardWriter() {
    }

    public static NewArticle write(String key, String type, LocalDate period, LocalDate date,
            Winner winner, List<String> podium) {
        String name = winner.name();
        String team = winner.team();
        String role = positionWithArticle(winner.position());
        long seed = winner.number() ^ date.toEpochDay();
        String month = month(period);
        String title;
        String description;
        String performance = performance(winner);
        switch (type) {
            case "month" -> {
                title = ClubNewsEditorial.choose(seed, List.of(name + ", le patron " + ofMonth(month),
                        name + " prend la lumière en " + month, "En " + month + ", " + name + " se distingue"));
                description = ClubNewsEditorial.describe("competition-award", seed, name, team, role, performance, month, ofClub(team));
            }
            case "player-of-season" -> {
                title = ClubNewsEditorial.choose(seed, List.of(name + " élu joueur de la saison",
                        name + " au sommet du championnat", "Le championnat a choisi " + name));
                description = ClubNewsEditorial.describe("league-player-award", seed, name, team, role, performance, "", ofClub(team));
            }
            case "top-scorer" -> {
                title = name + " termine meilleur buteur du championnat";
                description = name + " boucle le championnat avec " + goals(winner.goals()) + " en "
                        + appearances(winner.appearances()) + " sous les couleurs " + ofClub(team) + ".";
            }
            case "ballon-or" -> {
                title = ClubNewsEditorial.choose(seed, List.of("Le Ballon d’Or de Coach revient à " + name,
                        name + " décroche le Ballon d’Or de Coach", "Ballon d’Or de Coach, le sacre de " + name));
                description = ClubNewsEditorial.describe("ballon-award", seed, name, team, role, performance,
                        period.getYear() + "/" + (period.getYear() + 1), ofClub(team));
                if (winner.cupGoals() > 0) {
                    description += " Son parcours en coupe nationale lui a notamment valu "
                            + goals(winner.cupGoals()) + " en " + appearances(winner.cupAppearances()) + ".";
                }
                if (!podium.isEmpty()) {
                    description += " Podium — " + String.join(" · ", podium) + ".";
                }
            }
            default -> throw new IllegalArgumentException("Distinction inconnue " + type);
        }
        return new NewArticle(key, date, Category.AWARD, title, description, null);
    }

    static String performance(Winner winner) {
        boolean keeper = winner.position().equals("G");
        boolean defender = List.of("DC", "DG", "DD").contains(winner.position());
        String matches = appearances(winner.appearances());
        String scoring = goals(winner.goals()) + " en " + matches;
        String clean = count(winner.cleanSheets(), "match sans encaisser", "matchs sans encaisser");
        if (keeper && winner.saves() != null && winner.saves() > 0) {
            String direct = count(winner.saves(), "arrêt", "arrêts") + " en direct";
            return winner.cleanSheets() > 0 ? clean + " et " + direct : direct + " sur la période";
        }
        if ((keeper || defender) && winner.cleanSheets() > 0) {
            return winner.goals() > 0 ? clean + " et " + goals(winner.goals()) + " en " + matches
                    : clean + " en " + matches;
        }
        return winner.goals() > 0 ? scoring : matches + " sur la période";
    }

    public record Winner(long number, String name, String team, String position, int appearances,
            int goals, int cleanSheets, Long saves, int cupAppearances, int cupGoals) {
    }
}
