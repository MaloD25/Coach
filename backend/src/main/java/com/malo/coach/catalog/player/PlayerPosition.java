package com.malo.coach.catalog.player;

public enum PlayerPosition {
    G(Family.GOALKEEPER),
    DG(Family.DEFENDER), DC(Family.DEFENDER), DD(Family.DEFENDER),
    MDC(Family.MIDFIELDER), MC(Family.MIDFIELDER), MOC(Family.MIDFIELDER),
    AG(Family.FORWARD), BU(Family.FORWARD), AD(Family.FORWARD),
    MG(Family.MIDFIELDER), MD(Family.MIDFIELDER);

    public enum Family { GOALKEEPER, DEFENDER, MIDFIELDER, FORWARD }

    private final Family family;

    PlayerPosition(Family family) {
        this.family = family;
    }

    public Family family() {
        return family;
    }

    public PlayerPosition ratingPosition() {
        return switch (this) {
            case MG -> AG;
            case MD -> AD;
            default -> this;
        };
    }

    public static boolean accepts(String value) {
        for (PlayerPosition position : values()) {
            if (position.name().equals(value)) {
                return true;
            }
        }
        return false;
    }
}
