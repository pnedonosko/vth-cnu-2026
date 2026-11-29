package ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Pure Domain Unit Tests: PlayerPerformance Value Object")
class PlayerPerformanceTest {

    @Test
    @DisplayName("GIVEN valid metrics WHEN PlayerPerformance created THEN stores all fields")
    void shouldCreateValidPlayerPerformance() {
        var perf = new PlayerPerformance("p-001", 22, 12, 5, 310, false);

        assertEquals("p-001", perf.playerId());
        assertEquals(22, perf.kills());
        assertEquals(12, perf.deaths());
        assertEquals(5, perf.assists());
        assertEquals(310, perf.combatScore());
        assertFalse(perf.isAfk());
    }

    @Test
    @DisplayName("GIVEN zero metrics WHEN PlayerPerformance created THEN allows boundary zero values")
    void shouldAllowZeroPerformanceMetrics() {
        var perf = new PlayerPerformance("p-001", 0, 0, 0, 0, true);

        assertEquals(0, perf.kills());
        assertEquals(0, perf.deaths());
        assertEquals(0, perf.assists());
        assertEquals(0, perf.combatScore());
        assertTrue(perf.isAfk());
    }

    @Test
    @DisplayName("GIVEN null or blank playerId WHEN PlayerPerformance created THEN throws IllegalArgumentException")
    void shouldRejectNullOrBlankPlayerId() {
        assertThrows(IllegalArgumentException.class,
            () -> new PlayerPerformance(null, 10, 5, 3, 200, false));
        assertThrows(IllegalArgumentException.class,
            () -> new PlayerPerformance("   ", 10, 5, 3, 200, false));
    }

    @Test
    @DisplayName("GIVEN negative kills, deaths, assists, or combatScore WHEN created THEN throws IllegalArgumentException")
    void shouldRejectNegativeMetrics() {
        assertThrows(IllegalArgumentException.class,
            () -> new PlayerPerformance("p-001", -1, 5, 3, 200, false));
        assertThrows(IllegalArgumentException.class,
            () -> new PlayerPerformance("p-001", 10, -1, 3, 200, false));
        assertThrows(IllegalArgumentException.class,
            () -> new PlayerPerformance("p-001", 10, 5, -1, 200, false));
        assertThrows(IllegalArgumentException.class,
            () -> new PlayerPerformance("p-001", 10, 5, 3, -1, false));
    }
}
