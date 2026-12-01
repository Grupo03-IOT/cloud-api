package com.pe.cloudapi.monitoring.interfaces.rest.resources;

import com.pe.cloudapi.monitoring.domain.model.valueobjects.RoomMembership;

import java.time.OffsetDateTime;
import java.util.UUID;

/** La sala que ocupa un miembro y su coworking. */
public record RoomMembershipResource(UUID userId, UUID roomId, UUID siteId, OffsetDateTime joinedAt) {

    public static RoomMembershipResource of(RoomMembership membership) {
        return new RoomMembershipResource(membership.userId(), membership.roomId(),
                membership.siteId(), membership.joinedAt());
    }
}
