package com.pe.cloudapi.monitoring.interfaces.rest.resources;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Cambio de sala de un dispositivo.
 */
@Schema(description = "Device room change")
public record AssignDeviceRoomResource(

        @NotNull
        UUID roomId,

        @Schema(description = "Acepta mover un dispositivo que ya está en otra sala")
        Boolean confirmReassign
) {}
