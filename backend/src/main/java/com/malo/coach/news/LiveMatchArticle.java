package com.malo.coach.news;

import com.malo.coach.news.ClubNewsGenerator.MatchContext;
import com.malo.coach.news.ClubNewsRepository.Category;
import com.malo.coach.news.ClubNewsRepository.NewArticle;
import com.malo.coach.news.ClubNewsRepository.Score;
import com.malo.coach.news.MatchEditorialFacts.Moment;

final class LiveMatchArticle {
    private LiveMatchArticle() {
    }

    static NewArticle write(MatchContext match, MatchEditorialFacts facts) {
        String club = match.playerAtHome() ? match.homeTeam() : match.awayTeam();
        String opponent = match.playerAtHome() ? match.awayTeam() : match.homeTeam();
        int goals = match.playerAtHome() ? match.homeGoals() : match.awayGoals();
        int conceded = match.playerAtHome() ? match.awayGoals() : match.homeGoals();
        String score = goals + "–" + conceded;
        String where = match.playerAtHome() ? " devant son public" : " en déplacement";
        String title;
        String text;

        if (goals > conceded && (facts.comeback() != null || facts.lateWinner() != null || facts.finalLead() != null)) {
            Moment turningPoint = facts.lateWinner() != null ? facts.lateWinner()
                    : facts.comeback() != null ? facts.comeback() : facts.finalLead();
            boolean shortHanded = facts.ownDismissal() != null && facts.ownDismissal().minute() < turningPoint.minute();
            String prefix = shortHanded && facts.ownDismissals() == 1 ? "À dix, " : "";
            title = prefix + club + (facts.comeback() != null ? " renverse " + opponent
                    : facts.lateWinner() != null ? " arrache la victoire" : " fait la différence");
            if (facts.lateWinner() != null && title.length() < 175) {
                title += " à la " + minute(facts.lateWinner());
            }

            var lead = new StringBuilder();
            if (shortHanded) {
                lead.append(facts.ownDismissals() == 1 ? "Réduit à dix " : "En infériorité numérique ")
                        .append(dismissal(facts.ownDismissal())).append(facts.comeback() != null ? " " : ", ");
            }
            if (facts.comeback() != null) {
                lead.append(shortHanded ? "et mené au score, " : "Mené au score, ");
            }
            lead.append(club).append(" s’impose ").append(score).append(where).append(" ").append(SportsFrench.againstClub(opponent));
            if (facts.lateWinner() != null) {
                lead.append(" grâce au but de la victoire ").append(goal(facts.lateWinner())).append(".");
                if (facts.comeback() != null && facts.comeback().minute() != facts.lateWinner().minute()) {
                    lead.append(" Le club avait déjà renversé le score à la ").append(minute(facts.comeback())).append(".");
                }
            } else {
                lead.append(". ").append(facts.comeback() != null ? "Le score bascule à la " : "L’avantage devient définitif à la ")
                        .append(minute(turningPoint)).append(".");
            }
            if (facts.opponentDismissal() != null && facts.ownDismissal() == null) {
                lead.append(" ").append(opponent).append(" termine en infériorité numérique ")
                        .append(dismissal(facts.opponentDismissal())).append(".");
            }
            if (!shortHanded && facts.ownDismissal() != null) {
                lead.append(" Le club termine la rencontre en infériorité numérique ")
                        .append(dismissal(facts.ownDismissal())).append(".");
            }
            text = lead.toString();
        } else if (goals == conceded && (facts.lateEqualizer() != null || facts.deficit() >= 2)) {
            title = club + (facts.lateEqualizer() != null ? " égalise sur le fil" : " revient de loin");
            text = (facts.deficit() >= 2 ? "Mené de " + facts.deficit() + " buts, " : "") + club
                    + " revient à hauteur " + SportsFrench.ofClub(opponent) + " (" + score + ")";
            text += facts.lateEqualizer() == null ? "." : " grâce à un but égalisateur " + goal(facts.lateEqualizer()) + ".";
        } else if (facts.ownDismissal() != null || facts.opponentDismissal() != null) {
            boolean own = facts.ownDismissal() != null;
            Moment red = own ? facts.ownDismissal() : facts.opponentDismissal();
            String team = own ? club : opponent;
            title = team + " termine en infériorité numérique";
            text = team + " finit en infériorité numérique " + dismissal(red) + ". "
                    + club + " et " + opponent + " terminent sur le score de " + score + ".";
        } else {
            return null;
        }
        // Les deux noms d’équipes peuvent à eux seuls atteindre 200 caractères.
        if (title.length() > 200) {
            title = club + (goals > conceded ? " s’impose sur le score de " : " termine sur le score de ") + score;
        }
        if (match.homePenalties() != null && match.awayPenalties() != null) {
            int own = match.playerAtHome() ? match.homePenalties() : match.awayPenalties();
            int rival = match.playerAtHome() ? match.awayPenalties() : match.homePenalties();
            text += own > rival ? " Le club l’emporte finalement aux tirs au but (" + own + "–" + rival + ")."
                    : " Le club cède finalement aux tirs au but (" + own + "–" + rival + ").";
        }
        if (facts.upset()) {
            text += " La victoire revient à l’outsider de cette affiche.";
        }
        return new NewArticle("match:" + match.fixtureId() + ":result", match.date(), Category.MATCH, title, text,
                new Score(match.homeTeam(), match.awayTeam(), match.homeGoals(), match.awayGoals()));
    }

    private static String dismissal(Moment red) {
        return (red.player() == null ? "après une expulsion" : "après l’expulsion de " + red.player())
                + " à la " + minute(red);
    }

    private static String goal(Moment moment) {
        return (moment.player() == null ? "inscrit" : "signé par " + moment.player()) + " à la " + minute(moment);
    }

    private static String minute(Moment moment) {
        return moment.minute() + (moment.minute() == 1 ? "re" : "e") + " minute";
    }
}
