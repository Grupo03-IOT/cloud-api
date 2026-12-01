package com.pe.cloudapi.monitoring.domain.model.valueobjects;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * La sala que ocupa un miembro y el coworking al que pertenece esa sala.
 *
 * @param userId   cuenta del miembro (vive en iam)
 * @param roomId   sala que ocupa
 * @param siteId   coworking de la sala
 * @param joinedAt desde cuándo
 */
public record RoomMembership(UUID userId, UUID roomId, UUID siteId, OffsetDateTime joinedAt) {
}
