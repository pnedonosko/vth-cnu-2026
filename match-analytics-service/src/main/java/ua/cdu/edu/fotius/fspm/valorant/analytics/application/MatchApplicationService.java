package ua.cdu.edu.fotius.fspm.valorant.analytics.application;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.micronaut.http.HttpStatus;
import io.micronaut.http.client.exceptions.HttpClientResponseException;
import io.micronaut.http.exceptions.HttpStatusException;

import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.Match;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.MatchHistoryItem;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.MatchPlayerStats;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.repository.MatchRepository;
import ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.client.RankCalculatorClient;
import ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.client.RosterServiceClient;

import java.util.List;
import java.util.UUID;

@Singleton
public class MatchApplicationService {

    private static final Logger log = LoggerFactory.getLogger(MatchApplicationService.class);

    private final MatchRepository matchRepository;
    private final RankCalculatorClient rankClient;
    private final RosterServiceClient rosterClient;

    @Inject
    public MatchApplicationService(
            MatchRepository matchRepository,
            RankCalculatorClient rankClient,
            RosterServiceClient rosterClient) {
        this.matchRepository = matchRepository;
        this.rankClient = rankClient;
        this.rosterClient = rosterClient;
    }

    public record SubmitMatchCommand(
        String rosterId,
        String playerId,
        String mapName,
        boolean isWin,
        int roundMargin,
        int kills,
        int deaths,
        int assists,
        int combatScore,
        boolean isAfk
    ) {}

    public record MatchSubmissionResult(
        String matchId,
        int deltaRR,
        String tierStatus
    ) {}

    public MatchSubmissionResult submitMatch(SubmitMatchCommand request, String token) {

        // 1. Check roster status
        try {
            var roster = rosterClient.getRoster(request.rosterId(), token);

            if ("ARCHIVED".equals(roster.status())) {
                throw new HttpStatusException(
                    HttpStatus.CONFLICT,
                    "Match already submitted for roster " + request.rosterId()
                );
            }

            if (!"LOCKED".equals(roster.status())) {
                throw new HttpStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Roster must be LOCKED before match submission (current status: " + roster.status() + ")"
                );
            }

        } catch (HttpStatusException e) {
            throw e;
        } catch (HttpClientResponseException e) {
            if (e.getStatus().getCode() == 404) {
                throw new HttpStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Roster not found for roster " + request.rosterId()
                );
            }

            throw new HttpStatusException(
                HttpStatus.BAD_REQUEST,
                "Could not verify roster status for roster " + request.rosterId() + ": " + e.getMessage()
            );

        } catch (Exception e) {
            throw new HttpStatusException(
                HttpStatus.BAD_REQUEST,
                "Could not verify roster status for roster " + request.rosterId() + ": " + e.getMessage()
            );
        }

        // 2. Calculate rating
        String matchId = UUID.randomUUID().toString();

        var rankRes = rankClient.calculateRating(
            new RankCalculatorClient.RankCalculationRequest(
                request.isWin(),
                request.roundMargin(),
                request.kills(),
                request.deaths(),
                request.assists(),
                request.combatScore(),
                request.isAfk()
            )
        );

        log.info("Match rank calculated: deltaRR={}, tierStatus={}",
            rankRes.deltaRR(), rankRes.tierStatus());

        // 3. Archive roster
        try {
            rosterClient.archiveRoster(request.rosterId(), token);
            log.info("Roster {} archived", request.rosterId());

        } catch (HttpClientResponseException e) {
            if (e.getStatus().getCode() == 409) {
                throw new HttpStatusException(
                    HttpStatus.CONFLICT,
                    "Match already submitted for roster " + request.rosterId()
                );
            }

            throw new HttpStatusException(
                HttpStatus.BAD_REQUEST,
                "Failed to archive roster " + request.rosterId() + ": " + e.getMessage()
            );

        } catch (Exception e) {
            throw new HttpStatusException(
                HttpStatus.BAD_REQUEST,
                "Failed to archive roster " + request.rosterId() + ": " + e.getMessage()
            );
        }

        // 4. Save match and player statistics
        try {
            Match match = new Match(
                matchId,
                request.rosterId(),
                request.mapName(),
                request.isWin() ? "WIN" : "LOSS",
                request.roundMargin()
            );

            MatchPlayerStats stats = new MatchPlayerStats(
                request.playerId(),
                request.kills(),
                request.deaths(),
                request.assists(),
                request.combatScore(),
                rankRes.deltaRR(),
                rankRes.tierStatus()
            );

            matchRepository.save(match, stats);

        } catch (Exception e) {
            // Compensate: unarchive roster so the match can be retried
            try {
                rosterClient.unarchiveRoster(request.rosterId(), token);
                log.info("Compensation successful: roster {} unarchived", request.rosterId());
            } catch (Exception ignored) {
                log.warn("Compensation failed for roster {}: {}",
                    request.rosterId(), ignored.getMessage());
            }

            throw new HttpStatusException(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Failed to persist match: " + e.getMessage()
            );
        }

        log.info("Match recorded: matchId={}", matchId);

        return new MatchSubmissionResult(
            matchId,
            rankRes.deltaRR(),
            rankRes.tierStatus()
        );
    }

    public List<MatchHistoryItem> getMatchHistory(String playerId) {
        return matchRepository.findHistoryByPlayerId(playerId);
    }
}
