package com.pe.cloudapi.monitoring.interfaces.rest.resources;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.util.UUID;

/**
 * Edición de una sala: tipo y/o aforo. Debe llegar al menos uno.
 */
@Schema(description = "Room edit: type and/or people when occupied")
public record ClassifyRoomResource(

        @Schema(description = "Tipo a asignar. Debe pertenecer al mismo local que la sala")
        UUID roomTypeId,

        @Min(value = 1, message = "MONITORING_ROOM_CAPACITY_OUT_OF_RANGE")
        @Max(value = 500, message = "MONITORING_ROOM_CAPACITY_OUT_OF_RANGE")
        @Schema(description = "Personas cuando la sala está ocupada, entre 1 y 500")
        Integer capacity
) {}
