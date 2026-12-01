package com.malo.coach.news;

public record MatchEditorialFacts(Moment comeback, Moment finalLead, Moment lateWinner,
        Moment lateEqualizer, Moment ownDismissal, Moment opponentDismissal,
        int ownDismissals, int deficit, boolean upset) {
    public static final MatchEditorialFacts NONE = quick(false);

    public static MatchEditorialFacts quick(boolean upset) {
        return new MatchEditorialFacts(null, null, null, null, null, null, 0, 0, upset);
    }

    public record Moment(int minute, String player) {
    }
}
