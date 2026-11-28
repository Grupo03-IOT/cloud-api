package com.pe.cloudapi.monitoring.interfaces.rest.resources;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Alta de una sala.
 */
@Schema(description = "New room")
public record CreateRoomResource(

        @NotNull
        UUID siteId,

        @NotBlank @Size(max = 128)
        @Schema(description = "Nombre visible; no puede repetirse en el local", example = "Meeting room 1")
        String displayName,

        @Size(max = 64)
        @Schema(description = "Código del firmware. Si no llega, se deriva del nombre", example = "meeting-room-1")
        String code,

        @Schema(description = "Tipo de sala; sin él queda sin clasificar")
        UUID roomTypeId,

        @Min(value = 1, message = "MONITORING_ROOM_CAPACITY_OUT_OF_RANGE")
        @Max(value = 500, message = "MONITORING_ROOM_CAPACITY_OUT_OF_RANGE")
        @Schema(description = "Personas cuando la sala está ocupada, entre 1 y 500")
        Integer capacity
) {}
