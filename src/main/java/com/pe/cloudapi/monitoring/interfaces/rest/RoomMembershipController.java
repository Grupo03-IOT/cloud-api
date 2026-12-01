package com.pe.cloudapi.monitoring.interfaces.rest;

import com.pe.cloudapi.monitoring.application.internal.access.SiteAccess;
import com.pe.cloudapi.monitoring.domain.model.aggregates.Room;
import com.pe.cloudapi.monitoring.domain.model.aggregates.Site;
import com.pe.cloudapi.monitoring.domain.model.errors.MonitoringError;
import com.pe.cloudapi.monitoring.domain.ports.out.RoomRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.SiteAccessRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.SiteRepository;
import com.pe.cloudapi.monitoring.interfaces.rest.resources.RoomMembershipResource;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Un miembro ocupa una sala a la vez y, con ella, pertenece a su coworking.
 *
 * <p>Los miembros siguen viendo todas las salas y todos los coworkings; la sala
 * que ocupan solo decide en qué coworking aparecen para su administrador.
 */
@Tag(name = "Room membership", description = "The room a member occupies and, with it, their coworking")
@RestController
@RequestMapping(value = "/api/v1/rooms", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class RoomMembershipController {

    private final RoomRepository rooms;
    private final SiteRepository sites;
    private final SiteAccess siteAccess;
    private final SiteAccessRepository access;

    @GetMapping("/joined")
    @Operation(summary = "Room the signed-in member occupies", description = "204 if the member occupies no room.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The room and its coworking"),
            @ApiResponse(responseCode = "204", description = "The member occupies no room")
    })
    @PreAuthorize("hasRole('MEMBER')")
    public ResponseEntity<RoomMembershipResource> joinedRoom() {
        return siteAccess.currentUserId().flatMap(access::roomJoinedBy)
                .map(RoomMembershipResource::of).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/{roomId}/membership")
    @Operation(summary = "Join a room",
            description = """
                    The member occupies this room and becomes a member of its coworking, so the \
                    coworking's administrators see them. A member occupies one room at a time: \
                    joining another room leaves the previous one and its coworking.""")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Joined (joining the same room again is not an error)"),
            @ApiResponse(responseCode = "404", description = "MONITORING_ROOM_NOT_FOUND")
    })
    @PreAuthorize("hasRole('MEMBER')")
    public ResponseEntity<RoomMembershipResource> join(@PathVariable UUID roomId) {
        Room room = rooms.findById(roomId).orElseThrow(() -> MonitoringError.ROOM_NOT_FOUND.with(roomId));
        UUID userId = siteAccess.currentUserId().orElse(null);
        if (userId == null) {
            return ResponseEntity.noContent().build();
        }
        access.joinRoom(room.getSiteId(), room.getId(), userId);
        return access.roomJoinedBy(userId).map(RoomMembershipResource::of).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @DeleteMapping("/membership")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Leave the room", description = "Also leaves the room's coworking. Not an error if the member occupies no room.")
    @PreAuthorize("hasRole('MEMBER')")
    public void leave() {
        siteAccess.currentUserId().ifPresent(access::leaveRoom);
    }

    @GetMapping("/members")
    @Operation(summary = "Room each member occupies",
            description = "Members of the coworkings the administrator manages (every coworking for the platform administrator).")
    @PreAuthorize("hasRole('ADMIN')")
    public List<RoomMembershipResource> members() {
        var siteIds = siteAccess.restrictedSiteIds()
                .orElseGet(() -> sites.findAll().stream().map(Site::getId).collect(java.util.stream.Collectors.toSet()));
        return access.roomMembersOfSites(siteIds).stream().map(RoomMembershipResource::of).toList();
    }
}
