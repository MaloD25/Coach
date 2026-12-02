package com.malo.coach.club;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class ClubEconomyService {
    public enum Source {
        MATCH_WIN, COMPETITION_TITLE, STADIUM_UPGRADE, KIT_PURCHASE
    }

    public static class InsufficientFundsException extends RuntimeException {
    }

    private final JdbcTemplate jdbc;

    public ClubEconomyService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // Both operations require the calling transaction to hold the club's pessimistic lock.
    public void credit(Club club, Source source, long sourceId, long amount) {
        requirePositive(amount);
        post(club, source, sourceId, amount);
    }

    public boolean debit(Club club, Source source, long sourceId, long price) {
        requirePositive(price);
        return post(club, source, sourceId, -price);
    }

    private boolean post(Club club, Source source, long sourceId, long amount) {
        int inserted = jdbc.update("""
                INSERT INTO club_economy_transactions (club_id, source_type, source_id, amount)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (club_id, source_type, source_id) DO NOTHING
                """, club.getId(), source.name(), sourceId, amount);
        if (inserted == 0) {
            return false;
        }
        if (amount < 0 && club.getBalance() < -amount) {
            throw new InsufficientFundsException();
        }
        club.applyBalanceChange(amount);
        return true;
    }

    private static void requirePositive(long amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("Le montant doit être strictement positif.");
        }
    }
}
