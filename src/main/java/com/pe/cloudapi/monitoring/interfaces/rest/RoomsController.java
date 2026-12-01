package com.pe.cloudapi.monitoring.interfaces.rest;

import com.pe.cloudapi.monitoring.application.internal.access.SiteAccess;
import com.pe.cloudapi.monitoring.application.internal.ports.in.ClassifyRoomUseCase;
import com.pe.cloudapi.monitoring.application.internal.ports.in.DeleteRoomUseCase;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import com.pe.cloudapi.monitoring.application.internal.ports.in.CreateRoomUseCase;
import com.pe.cloudapi.monitoring.application.internal.ports.in.GetLatestReadingUseCase;
import com.pe.cloudapi.monitoring.application.internal.ports.in.GetReadingsInRangeUseCase;
import com.pe.cloudapi.monitoring.application.internal.ports.in.GetRoomUseCase;
import com.pe.cloudapi.monitoring.application.internal.ports.in.ListRoomsUseCase;
import com.pe.cloudapi.monitoring.application.internal.ports.in.ListUnclassifiedRoomsUseCase;
import com.pe.cloudapi.monitoring.application.internal.results.RoomReadings;
import com.pe.cloudapi.monitoring.domain.model.aggregates.Room;
import com.pe.cloudapi.monitoring.domain.model.commands.ClassifyRoomCommand;
import com.pe.cloudapi.monitoring.domain.model.commands.RegisterRoomCommand;
import com.pe.cloudapi.monitoring.domain.model.queries.GetLatestReadingQuery;
import com.pe.cloudapi.monitoring.domain.model.queries.GetReadingsInRangeQuery;
import com.pe.cloudapi.monitoring.domain.model.queries.GetRoomQuery;
import com.pe.cloudapi.monitoring.interfaces.rest.resources.ClassifyRoomResource;
import com.pe.cloudapi.monitoring.interfaces.rest.resources.CreateRoomResource;
import com.pe.cloudapi.monitoring.interfaces.rest.resources.ReadingResource;
import com.pe.cloudapi.monitoring.interfaces.rest.resources.RoomResource;
import com.pe.cloudapi.monitoring.interfaces.rest.transform.ReadingResourceAssemblerFromDomain;
import com.pe.cloudapi.monitoring.interfaces.rest.transform.RoomResourceAssembler;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Consulta de salas y de su telemetría.
 *
 * <p>Es lo que consumen la aplicación web y la móvil.
 *
 * <p>El controlador solo traduce: recibe parámetros HTTP, invoca un caso de uso
 * y convierte el resultado a recursos. No decide nada ni junta piezas — para
 * eso están los casos de uso.
 */
@Tag(name = "Rooms", description = "Room directory and telemetry queries")
@RestController
@RequestMapping(value = "/api/v1/rooms", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class RoomsController {

    private final ListRoomsUseCase listRoomsUseCase;
    private final ListUnclassifiedRoomsUseCase listUnclassifiedRoomsUseCase;
    private final GetRoomUseCase getRoomUseCase;
    private final GetReadingsInRangeUseCase getReadingsInRangeUseCase;
    private final GetLatestReadingUseCase getLatestReadingUseCase;
    private final ClassifyRoomUseCase classifyRoomUseCase;
    private final CreateRoomUseCase createRoomUseCase;
    private final RoomResourceAssembler roomAssembler;
    private final SiteAccess siteAccess;
    private final DeleteRoomUseCase deleteRoomUseCase;
    private final ReadingResourceAssemblerFromDomain readingAssembler;

    /**
     * Directorio de salas con el resumen de su última lectura.
     */
    @GetMapping
    @Operation(
            summary = "List rooms with their latest reading",
            description = """
                    Returns every active room together with a summary of its most \
                    recent reading, including how many seconds old that reading is. \
                    Consumers decide what counts as too old for their use case.""")
    @PreAuthorize("hasAnyRole('ADMIN', 'MEMBER')")
    public List<RoomResource> listRooms() {
        return listRoomsUseCase.execute().stream()
                .filter(snapshot -> siteAccess.canSeeSite(snapshot.room().getSiteId()))
                .map(roomAssembler::toResource)
                .toList();
    }

    /**
     * Salas que aparecieron solas y nadie ha clasificado todavía.
     */
    @GetMapping("/unclassified")
    @Operation(summary = "List auto-registered rooms awaiting classification")
    @PreAuthorize("hasAnyRole('ADMIN', 'MEMBER')")
    public List<RoomResource> listUnclassified() {
        return listUnclassifiedRoomsUseCase.execute().stream()
                .filter(snapshot -> siteAccess.canSeeSite(snapshot.room().getSiteId()))
                .map(roomAssembler::toResource)
                .toList();
    }

    @GetMapping("/{roomId}")
    @Operation(summary = "Get a single room")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Room found"),
            @ApiResponse(responseCode = "404", description = "Room does not exist")
    })
    @PreAuthorize("hasAnyRole('ADMIN', 'MEMBER')")
    public RoomResource getRoom(@PathVariable UUID roomId) {
        siteAccess.requireRoom(roomId);
        return roomAssembler.toResource(getRoomUseCase.execute(new GetRoomQuery(roomId)));
    }

    /**
     * Serie temporal de una sala.
     *
     * <p>El rango es obligatorio. No se asume ninguna ventana por defecto:
     * decidir qué periodo mirar es del cliente, y devolverle en silencio uno
     * que no pidió es peor que rechazar la petición.
     */
    @GetMapping("/{roomId}/readings")
    @Operation(
            summary = "Get per-minute readings for a room",
            description = "Both ends of the range are required.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Readings returned"),
            @ApiResponse(responseCode = "400",
                    description = "Missing, inverted or invalid range"),
            @ApiResponse(responseCode = "404", description = "Room does not exist")
    })
    @PreAuthorize("hasAnyRole('ADMIN', 'MEMBER')")
    public List<ReadingResource> getReadings(
            @PathVariable UUID roomId,

            @Parameter(description = "Inicio del rango, UTC", required = true)
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,

            @Parameter(description = "Fin del rango, UTC", required = true)
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to) {
        siteAccess.requireRoom(roomId);

        return toResources(getReadingsInRangeUseCase.execute(
                new GetReadingsInRangeQuery(roomId, from, to)));
    }

    @GetMapping("/{roomId}/readings/latest")
    @Operation(summary = "Get the most recent reading for a room")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Reading returned"),
            @ApiResponse(responseCode = "404", description = "Room does not exist, "
                    + "or has not reported yet")
    })
    @PreAuthorize("hasAnyRole('ADMIN', 'MEMBER')")
    public ReadingResource getLatestReading(@PathVariable UUID roomId) {
        siteAccess.requireRoom(roomId);
        return toResources(getLatestReadingUseCase.execute(new GetLatestReadingQuery(roomId))).getFirst();
    }

    /**
     * Asigna un tipo a la sala.
     *
     * <p>Es lo que la saca de la bandeja de pendientes: hasta que se clasifica
     * no tiene umbrales aplicables.
     */
    /**
     * Alta manual de una sala, sin esperar a que un dispositivo reporte.
     */
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Register a room")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Room created"),
            @ApiResponse(responseCode = "400", description = "Invalid body"),
            @ApiResponse(responseCode = "404", description = "MONITORING_SITE_NOT_FOUND"),
            @ApiResponse(responseCode = "409",
                    description = "MONITORING_ROOM_NAME_DUPLICATED in the site")
    })
    @PreAuthorize("hasRole('ADMIN')")
    public RoomResource createRoom(@Valid @RequestBody CreateRoomResource resource) {
        siteAccess.requireSite(resource.siteId());
        siteAccess.requireRoomType(resource.roomTypeId());
        return roomAssembler.toResource(createRoomUseCase.execute(new RegisterRoomCommand(
                resource.siteId(), resource.displayName(), resource.code(),
                resource.roomTypeId(), resource.capacity())));
    }

    @PatchMapping(value = "/{roomId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Assign a room type and/or the people-when-occupied of a room")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Room updated"),
            @ApiResponse(responseCode = "400",
                    description = "Neither room_type_id nor capacity sent, or capacity outside 1..500"),
            @ApiResponse(responseCode = "404", description = "Room or room type not found"),
            @ApiResponse(responseCode = "422",
                    description = "The room type belongs to a different site")
    })
    @PreAuthorize("hasRole('ADMIN')")
    public RoomResource classifyRoom(@PathVariable UUID roomId,
                                     @Valid @RequestBody ClassifyRoomResource resource) {
        siteAccess.requireRoom(roomId);
        siteAccess.requireRoomType(resource.roomTypeId());
        return roomAssembler.toResource(classifyRoomUseCase.execute(
                new ClassifyRoomCommand(roomId, resource.roomTypeId(), resource.capacity())));
    }

    @DeleteMapping("/{roomId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a room",
            description = """
                    Soft delete: the room is no longer listed or readable, but its                     readings, alerts and reports are kept. Its devices are deleted                     with it, so their codes can be registered in another room. If an                     Edge keeps reporting, room and device are registered again automatically.""")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Room deleted"),
            @ApiResponse(responseCode = "404", description = "MONITORING_ROOM_NOT_FOUND")
    })
    @PreAuthorize("hasRole('ADMIN')")
    public void deleteRoom(@PathVariable UUID roomId) {
        siteAccess.requireRoom(roomId);
        deleteRoomUseCase.execute(roomId);
    }

    private List<ReadingResource> toResources(RoomReadings result) {
        return result.readings().stream()
                .map(reading -> readingAssembler.toResource(reading, result.room().getCode()))
                .toList();
    }
}
