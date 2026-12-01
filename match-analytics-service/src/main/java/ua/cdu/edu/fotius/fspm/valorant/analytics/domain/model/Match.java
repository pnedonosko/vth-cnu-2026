package ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model;

public record Match(
    String id,
    String rosterId,
    String mapName,
    String result,
    int roundMargin
) {}
