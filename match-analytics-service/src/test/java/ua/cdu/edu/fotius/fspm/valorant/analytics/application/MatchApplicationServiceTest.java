package ua.cdu.edu.fotius.fspm.valorant.analytics.application;

import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.client.exceptions.HttpClientResponseException;
import io.micronaut.http.exceptions.HttpStatusException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.Match;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.MatchHistoryItem;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.PlayerPerformance;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.repository.MatchRepository;
import ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.client.RankCalculatorClient;
import ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.client.RosterServiceClient;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("Application Unit Tests: MatchApplicationService")
class MatchApplicationServiceTest {

    private MatchRepository matchRepository;
    private RankCalculatorClient rankClient;
    private RosterServiceClient rosterClient;
    private MatchApplicationService service;

    @BeforeEach
    void setUp() {
        matchRepository = mock(MatchRepository.class);
        rankClient = mock(RankCalculatorClient.class);
        rosterClient = mock(RosterServiceClient.class);
        service = new MatchApplicationService(matchRepository, rankClient, rosterClient);
    }

    private static PlayerPerformance samplePerformance() {
        return new PlayerPerformance("p-001", 22, 12, 5, 310, false);
    }

    private static RosterServiceClient.RosterResponse rosterWithStatus(String status) {
        return new RosterServiceClient.RosterResponse("r-101", "p-001", "Ascent", status, null, null);
    }

    @Test
    @DisplayName("GIVEN LOCKED roster WHEN submitMatch called THEN calculates rating, archives roster, and saves match in order")
    void shouldSubmitMatchSuccessfully() {
        when(rosterClient.getRoster("r-101", "Bearer tok")).thenReturn(rosterWithStatus("LOCKED"));
        when(rankClient.calculateRating(any())).thenReturn(new RankCalculatorClient.RankCalculationResponse(25, "PROMOTED"));

        Match match = service.submitMatch("r-101", "Ascent", true, 5, samplePerformance(), "Bearer tok");

        assertNotNull(match.getId());
        assertEquals("r-101", match.getRosterId());
        assertEquals("Ascent", match.getMapName());
        assertEquals("WIN", match.getResultLabel());
        assertEquals(25, match.getDeltaRR());
        assertEquals("PROMOTED", match.getTierStatus());

        InOrder inOrder = inOrder(rosterClient, rankClient, matchRepository);
        inOrder.verify(rosterClient).getRoster("r-101", "Bearer tok");
        inOrder.verify(rankClient).calculateRating(new RankCalculatorClient.RankCalculationRequest(
            true, 5, 22, 12, 5, 310, false
        ));
        inOrder.verify(rosterClient).archiveRoster("r-101", "Bearer tok");
        inOrder.verify(matchRepository).save(match);
    }

    @Test
    @DisplayName("GIVEN invalid domain input WHEN submitMatch called THEN fails fast without calling external dependencies")
    void shouldFailFastOnInvalidDomainInput() {
        assertThrows(IllegalArgumentException.class,
            () -> service.submitMatch("r-101", "", true, 5, samplePerformance(), "Bearer tok"));

        verifyNoInteractions(rosterClient, rankClient, matchRepository);
    }

    @Test
    @DisplayName("GIVEN ARCHIVED roster WHEN submitMatch called THEN throws 409 Conflict")
    void shouldThrowConflictWhenRosterAlreadyArchived() {
        when(rosterClient.getRoster("r-101", "Bearer tok")).thenReturn(rosterWithStatus("ARCHIVED"));

        HttpStatusException ex = assertThrows(HttpStatusException.class,
            () -> service.submitMatch("r-101", "Ascent", true, 5, samplePerformance(), "Bearer tok"));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        verifyNoInteractions(rankClient, matchRepository);
        verify(rosterClient, never()).archiveRoster(any(), any());
    }

    @Test
    @DisplayName("GIVEN DRAFT roster WHEN submitMatch called THEN throws 400 Bad Request")
    void shouldThrowBadRequestWhenRosterNotLocked() {
        when(rosterClient.getRoster("r-101", "Bearer tok")).thenReturn(rosterWithStatus("DRAFT"));

        HttpStatusException ex = assertThrows(HttpStatusException.class,
            () -> service.submitMatch("r-101", "Ascent", true, 5, samplePerformance(), "Bearer tok"));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        verifyNoInteractions(rankClient, matchRepository);
        verify(rosterClient, never()).archiveRoster(any(), any());
    }

    @Test
    @DisplayName("GIVEN roster not found (404) WHEN submitMatch called THEN throws 400 Bad Request")
    void shouldThrowBadRequestWhenRosterReturns404() {
        when(rosterClient.getRoster("r-404", "Bearer tok"))
            .thenThrow(new HttpClientResponseException("Not found", HttpResponse.notFound()));

        HttpStatusException ex = assertThrows(HttpStatusException.class,
            () -> service.submitMatch("r-404", "Ascent", true, 5, samplePerformance(), "Bearer tok"));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        verifyNoInteractions(rankClient, matchRepository);
    }

    @Test
    @DisplayName("GIVEN archiveRoster returns 409 WHEN submitMatch called THEN throws 409 Conflict and does not save")
    void shouldThrowConflictWhenArchiveReturns409() {
        when(rosterClient.getRoster("r-101", "Bearer tok")).thenReturn(rosterWithStatus("LOCKED"));
        when(rankClient.calculateRating(any())).thenReturn(new RankCalculatorClient.RankCalculationResponse(20, "MAINTAINED"));
        doThrow(new HttpClientResponseException("Conflict", HttpResponse.status(HttpStatus.CONFLICT)))
            .when(rosterClient).archiveRoster("r-101", "Bearer tok");

        HttpStatusException ex = assertThrows(HttpStatusException.class,
            () -> service.submitMatch("r-101", "Ascent", true, 5, samplePerformance(), "Bearer tok"));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        verifyNoInteractions(matchRepository);
    }

    @Test
    @DisplayName("GIVEN matchRepository.save fails WHEN submitMatch called THEN compensates by unarchiving roster and throws 500")
    void shouldCompensateUnarchiveWhenSaveFails() {
        when(rosterClient.getRoster("r-101", "Bearer tok")).thenReturn(rosterWithStatus("LOCKED"));
        when(rankClient.calculateRating(any())).thenReturn(new RankCalculatorClient.RankCalculationResponse(20, "MAINTAINED"));
        doThrow(new RuntimeException("DB connection lost")).when(matchRepository).save(any());

        HttpStatusException ex = assertThrows(HttpStatusException.class,
            () -> service.submitMatch("r-101", "Ascent", true, 5, samplePerformance(), "Bearer tok"));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, ex.getStatus());
        verify(rosterClient).unarchiveRoster("r-101", "Bearer tok");
    }

    @Test
    @DisplayName("GIVEN matchRepository.save and unarchive both fail WHEN submitMatch called THEN still throws 500")
    void shouldStillThrow500IfCompensationAlsoFails() {
        when(rosterClient.getRoster("r-101", "Bearer tok")).thenReturn(rosterWithStatus("LOCKED"));
        when(rankClient.calculateRating(any())).thenReturn(new RankCalculatorClient.RankCalculationResponse(20, "MAINTAINED"));
        doThrow(new RuntimeException("DB down")).when(matchRepository).save(any());
        doThrow(new RuntimeException("Roster service down")).when(rosterClient).unarchiveRoster("r-101", "Bearer tok");

        HttpStatusException ex = assertThrows(HttpStatusException.class,
            () -> service.submitMatch("r-101", "Ascent", true, 5, samplePerformance(), "Bearer tok"));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, ex.getStatus());
        verify(rosterClient).unarchiveRoster("r-101", "Bearer tok");
    }

    @Test
    @DisplayName("GIVEN playerId WHEN getMatchHistory called THEN delegates to MatchRepository")
    void shouldDelegateMatchHistoryToRepository() {
        var expected = List.of(new MatchHistoryItem("m-1", "Ascent", "WIN", 25, "PROMOTED"));
        when(matchRepository.findHistoryByPlayerId("p-001")).thenReturn(expected);

        List<MatchHistoryItem> actual = service.getMatchHistory("p-001");

        assertEquals(expected, actual);
        verify(matchRepository).findHistoryByPlayerId("p-001");
    }
}
