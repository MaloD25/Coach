package com.malo.coach.calendar;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;

@Service
class PostMatchSportingProgress {
    // Five national cup rounds, thirteen C1 rounds and seven C3 rounds.
    private static final int MAX_NEUTRAL_ROUNDS = 25;
    private static final Logger LOG = LoggerFactory.getLogger(PostMatchSportingProgress.class);

    private final SportingSeasonProgressService progress;

    PostMatchSportingProgress(SportingSeasonProgressService progress) {
        this.progress = progress;
    }

    // Called after the score command has returned. Each neutral round has its own transaction.
    void advance(String ownerEmail, long matchId) {
        try {
            for (int step = 0; step < MAX_NEUTRAL_ROUNDS; step++) {
                if (!progress.advanceAfterMatch(ownerEmail, matchId)) return;
            }
        } catch (DataAccessException | TransactionException | IllegalStateException exception) {
            LOG.warn("Progression automatique interrompue après le match {}. Reprise via le calendrier.", matchId, exception);
        }
    }
}
