package ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Pure Domain Unit Tests: Match Entity")
class MatchTest {

    private static PlayerPerformance validPerformance() {
        return new PlayerPerformance("p-001", 20, 10, 4, 280, false);
    }

    @Test
    @DisplayName("GIVEN valid arguments and explicit id WHEN Match created THEN preserves id and WIN label")
    void shouldCreateMatchWithExplicitIdAndWinLabel() {
        var perf = validPerformance();
        var match = new Match("m-101", "r-101", "Ascent", true, 5, perf, 24, "PROMOTED");

        assertEquals("m-101", match.getId());
        assertEquals("r-101", match.getRosterId());
        assertEquals("Ascent", match.getMapName());
        assertTrue(match.isWin());
        assertEquals("WIN", match.getResultLabel());
        assertEquals(5, match.getRoundMargin());
        assertEquals(perf, match.getPerformance());
        assertEquals(24, match.getDeltaRR());
        assertEquals("PROMOTED", match.getTierStatus());
    }

    @Test
    @DisplayName("GIVEN null or blank id WHEN Match created THEN generates valid UUID and LOSS label when isWin is false")
    void shouldGenerateUuidWhenIdBlankAndReturnLossLabel() {
        var matchFromNull = new Match(null, "r-101", "Bind", false, 1, validPerformance(), -18, "DEMOTED");
        var matchFromBlank = new Match("  ", "r-101", "Haven", false, 13, validPerformance(), -10, "MAINTAINED");

        assertNotNull(matchFromNull.getId());
        assertDoesNotThrow(() -> UUID.fromString(matchFromNull.getId()));
        assertEquals("LOSS", matchFromNull.getResultLabel());

        assertNotNull(matchFromBlank.getId());
        assertDoesNotThrow(() -> UUID.fromString(matchFromBlank.getId()));
        assertEquals(13, matchFromBlank.getRoundMargin());
    }

    @Test
    @DisplayName("GIVEN null or blank rosterId WHEN Match created THEN throws IllegalArgumentException")
    void shouldRejectNullOrBlankRosterId() {
        var perf = validPerformance();
        assertThrows(IllegalArgumentException.class,
            () -> new Match("m-1", null, "Ascent", true, 5, perf, 20, "MAINTAINED"));
        assertThrows(IllegalArgumentException.class,
            () -> new Match("m-1", "   ", "Ascent", true, 5, perf, 20, "MAINTAINED"));
    }

    @Test
    @DisplayName("GIVEN null or blank mapName WHEN Match created THEN throws IllegalArgumentException")
    void shouldRejectNullOrBlankMapName() {
        var perf = validPerformance();
        assertThrows(IllegalArgumentException.class,
            () -> new Match("m-1", "r-101", null, true, 5, perf, 20, "MAINTAINED"));
        assertThrows(IllegalArgumentException.class,
            () -> new Match("m-1", "r-101", "", true, 5, perf, 20, "MAINTAINED"));
    }

    @Test
    @DisplayName("GIVEN roundMargin outside 1..13 WHEN Match created THEN throws IllegalArgumentException")
    void shouldRejectInvalidRoundMargin() {
        var perf = validPerformance();
        assertThrows(IllegalArgumentException.class,
            () -> new Match("m-1", "r-101", "Ascent", true, 0, perf, 20, "MAINTAINED"));
        assertThrows(IllegalArgumentException.class,
            () -> new Match("m-1", "r-101", "Ascent", true, -3, perf, 20, "MAINTAINED"));
        assertThrows(IllegalArgumentException.class,
            () -> new Match("m-1", "r-101", "Ascent", true, 14, perf, 20, "MAINTAINED"));
    }

    @Test
    @DisplayName("GIVEN null performance WHEN Match created THEN throws IllegalArgumentException")
    void shouldRejectNullPerformance() {
        assertThrows(IllegalArgumentException.class,
            () -> new Match("m-1", "r-101", "Ascent", true, 5, null, 20, "MAINTAINED"));
    }
}
