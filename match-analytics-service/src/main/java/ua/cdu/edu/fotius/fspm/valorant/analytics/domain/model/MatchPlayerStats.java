package ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model;

public record MatchPlayerStats(
    String playerId,
    int kills,
    int deaths,
    int assists,
    int combatScore,
    int deltaRR,
    String tierStatus
) {}
