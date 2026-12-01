package com.pe.cloudapi.monitoring.interfaces.rest;

import com.pe.cloudapi.monitoring.application.internal.access.CredentialSite;
import com.pe.cloudapi.monitoring.application.internal.access.SiteAccess;
import com.pe.cloudapi.monitoring.domain.model.aggregates.Room;
import com.pe.cloudapi.monitoring.domain.model.aggregates.Site;
import com.pe.cloudapi.monitoring.domain.model.errors.MonitoringError;
import com.pe.cloudapi.monitoring.domain.model.valueobjects.LiveSample;
import com.pe.cloudapi.monitoring.domain.ports.out.LiveSampleRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.RoomRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.SiteRepository;
import com.pe.cloudapi.monitoring.interfaces.rest.resources.LiveSampleBatchResource;
import com.pe.cloudapi.monitoring.interfaces.rest.resources.LiveSampleResource;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

/**
 * Muestras en vivo: el Edge envía cada pocos segundos la última de cada sala y la
 * página la consulta para mostrar el valor actual sin esperar al minuto agregado.
 */
@Tag(name = "Live samples", description = "Latest sample of each room, every few seconds")
@RestController
@RequiredArgsConstructor
public class LiveSamplesController {

    private final SiteRepository sites;
    private final RoomRepository rooms;
    private final LiveSampleRepository liveSamples;
    private final SiteAccess siteAccess;

    @PostMapping(value = "/api/v1/live-samples", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Store the latest live sample of each room",
            description = """
                    Sent by the Edge every few seconds with the same credential it uses for readings. \
                    Only the newest sample per room is kept; an older one is ignored. Rooms the cloud \
                    does not know yet are skipped: they are registered with their first minute.""")
    @ApiResponses({
            @ApiResponse(responseCode = "202", description = "Samples accepted"),
            @ApiResponse(responseCode = "400", description = "Malformed samples"),
            @ApiResponse(responseCode = "404", description = "No site has that code")
    })
    @PreAuthorize("hasAuthority('SCOPE_readings:write')")
    public ResponseEntity<Map<String, Integer>> store(@Valid @RequestBody LiveSampleBatchResource batch) {
        String siteCode = CredentialSite.effectiveSiteCode(batch.siteCode());
        Site site = sites.findByCode(siteCode).orElseThrow(() -> MonitoringError.SITE_NOT_FOUND.with(siteCode));
        int stored = 0;
        for (var item : batch.samples()) {
            var room = rooms.findBySiteIdAndCode(site.getId(), item.roomCode());
            if (room.isEmpty()) {
                continue;
            }
            liveSamples.saveIfNewer(new LiveSample(room.get().getId(), item.ts(), null,
                    item.laeq(), item.tempC(), item.rhPct(), item.movement(), item.distanceCm()));
            stored++;
        }
        return ResponseEntity.accepted().body(Map.of("stored", stored, "skipped", batch.samples().size() - stored));
    }

    @GetMapping(value = "/api/v1/rooms/{roomId}/live", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Latest live sample of a room",
            description = "204 if the room has none. age_seconds tells how fresh it is.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The latest sample"),
            @ApiResponse(responseCode = "204", description = "The room has no live sample"),
            @ApiResponse(responseCode = "404", description = "MONITORING_ROOM_NOT_FOUND")
    })
    @PreAuthorize("hasAnyRole('ADMIN', 'MEMBER')")
    public ResponseEntity<LiveSampleResource> latest(@PathVariable UUID roomId) {
        siteAccess.requireRoom(roomId);
        Room room = rooms.findById(roomId).orElseThrow(() -> MonitoringError.ROOM_NOT_FOUND.with(roomId));
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return liveSamples.findByRoomId(room.getId())
                .map(sample -> ResponseEntity.ok(LiveSampleResource.of(sample, now)))
                .orElseGet(() -> ResponseEntity.noContent().build());
    }
}
