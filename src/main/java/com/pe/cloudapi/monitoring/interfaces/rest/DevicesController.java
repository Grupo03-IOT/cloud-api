package com.pe.cloudapi.monitoring.interfaces.rest;

import com.pe.cloudapi.monitoring.application.internal.access.SiteAccess;

import com.pe.cloudapi.monitoring.application.internal.ports.in.AssignDeviceRoomUseCase;
import com.pe.cloudapi.monitoring.application.internal.ports.in.ListDevicesUseCase;
import com.pe.cloudapi.monitoring.application.internal.ports.in.RegisterDeviceUseCase;
import com.pe.cloudapi.monitoring.domain.model.commands.AssignDeviceRoomCommand;
import com.pe.cloudapi.monitoring.domain.model.commands.RegisterDeviceCommand;
import com.pe.cloudapi.monitoring.interfaces.rest.resources.AssignDeviceRoomResource;
import com.pe.cloudapi.monitoring.interfaces.rest.resources.CreateDeviceResource;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import com.pe.cloudapi.monitoring.domain.model.queries.ListDevicesQuery;
import com.pe.cloudapi.monitoring.interfaces.rest.resources.DeviceResource;
import com.pe.cloudapi.monitoring.interfaces.rest.transform.DeviceResourceAssembler;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Los módulos ESP32 que reportan por las salas.
 */
@Tag(name = "Devices", description = "ESP32 modules and their health")
@RestController
@RequestMapping(value = "/api/v1/devices", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class DevicesController {

    private final ListDevicesUseCase listDevicesUseCase;
    private final RegisterDeviceUseCase registerDeviceUseCase;
    private final AssignDeviceRoomUseCase assignDeviceRoomUseCase;
    private final DeviceResourceAssembler assembler;
    private final SiteAccess siteAccess;

    @GetMapping
    @Operation(
            summary = "List devices and whether they are silent",
            description = """
                    Silent means no batch reached the Edge for more than five minutes, \
                    or none ever did. It is worked out at query time from the last batch.""")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Devices returned"),
            @ApiResponse(responseCode = "404", description = "MONITORING_SITE_NOT_FOUND for an unknown siteId")
    })
    @PreAuthorize("hasRole('ADMIN')")
    public List<DeviceResource> list(
            @Parameter(description = "Solo los de esta sala")
            @RequestParam(required = false) UUID roomId,

            @Parameter(description = "Solo los de las salas de este local")
            @RequestParam(required = false) UUID siteId) {
        siteAccess.requireRoom(roomId);
        siteAccess.requireSite(siteId);
        var visible = siteAccess.restrictedRoomIds();
        return listDevicesUseCase.execute(new ListDevicesQuery(roomId, siteId)).stream()
                .filter(status -> visible.map(ids -> ids.contains(status.device().getRoomId())).orElse(true))
                .map(assembler::toResource)
                .toList();
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Pre-register a device in a room")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Device created"),
            @ApiResponse(responseCode = "404", description = "MONITORING_ROOM_NOT_FOUND"),
            @ApiResponse(responseCode = "409", description = "MONITORING_DEVICE_CODE_DUPLICATED")
    })
    @PreAuthorize("hasRole('ADMIN')")
    public DeviceResource create(@Valid @RequestBody CreateDeviceResource resource) {
        siteAccess.requireRoom(resource.roomId());
        return assembler.toResource(registerDeviceUseCase.execute(
                new RegisterDeviceCommand(resource.code(), resource.roomId())));
    }

    @PatchMapping(value = "/{deviceId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Move a device to a room",
            description = """
                    If the device is already in another room the change needs \
                    confirm_reassign = true; otherwise the answer is 409 \
                    MONITORING_DEVICE_ALREADY_LINKED with current_room_id and \
                    current_room_code under 'details'.""")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Device moved"),
            @ApiResponse(responseCode = "404", description = "Device or room not found"),
            @ApiResponse(responseCode = "409", description = "MONITORING_DEVICE_ALREADY_LINKED")
    })
    @PreAuthorize("hasRole('ADMIN')")
    public DeviceResource assignRoom(@PathVariable UUID deviceId,
                                     @Valid @RequestBody AssignDeviceRoomResource resource) {
        siteAccess.requireDevice(deviceId);
        siteAccess.requireRoom(resource.roomId());
        return assembler.toResource(assignDeviceRoomUseCase.execute(new AssignDeviceRoomCommand(
                deviceId, resource.roomId(), Boolean.TRUE.equals(resource.confirmReassign()))));
    }
}
