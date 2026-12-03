package com.malo.coach.news;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.Locale;

public final class SportsFrench {
    private SportsFrench() {
    }

    public static String position(String code) {
        return switch (code) {
            case "G" -> "gardien";
            case "DC" -> "défenseur central";
            case "DG" -> "latéral gauche";
            case "DD" -> "latéral droit";
            case "MDC" -> "milieu défensif";
            case "MC" -> "milieu de terrain";
            case "MG" -> "milieu gauche";
            case "MD" -> "milieu droit";
            case "MOC" -> "milieu offensif";
            case "AG" -> "ailier gauche";
            case "AD" -> "ailier droit";
            case "BU" -> "avant-centre";
            default -> "joueur";
        };
    }

    public static String count(long number, String singular, String plural) {
        return number == 1 ? "un " + singular : number + " " + plural;
    }

    public static String appearances(int number) {
        return number == 1 ? "une apparition" : number + " apparitions";
    }

    public static String goals(long number) {
        return count(number, "but", "buts");
    }

    static String month(LocalDate date) {
        return date.getMonth().getDisplayName(TextStyle.FULL, Locale.FRENCH);
    }

    static String positionWithArticle(String code) {
        String role = position(code);
        return switch (code) {
            case "AG", "AD", "BU" -> "l’" + role;
            default -> "le " + role;
        };
    }

    static String ofClub(String team) {
        String name = clubWithArticle(team);
        if (name.startsWith("le ")) {
            return "du " + name.substring(3);
        }
        return "de " + name;
    }

    static String againstClub(String team) {
        String name = clubWithArticle(team);
        return name.startsWith("le ") ? "face au " + name.substring(3) : "face à " + name;
    }

    static String clubWithArticle(String team) {
        String prefix = team.split(" ", 2)[0];
        return switch (prefix) {
            case "FC", "SC", "Stade", "Racing" -> "le " + team;
            case "AC", "AS", "US", "Union", "Olympique" -> "l’" + team;
            default -> team;
        };
    }

    static String atStadium(String name) {
        String prefix = name.split(" ", 2)[0];
        return switch (prefix) {
            case "Stade", "Parc" -> "au " + name;
            case "Arène" -> "à l’" + name;
            default -> "dans les tribunes de l’enceinte " + name;
        };
    }

    static String ofMonth(String month) {
        return switch (month) {
            case "avril", "août", "octobre" -> "d’" + month;
            default -> "de " + month;
        };
    }
}
