package com.pe.cloudapi.monitoring.interfaces.rest.resources;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Pre-registro de un dispositivo en una sala.
 */
@Schema(description = "New device")
public record CreateDeviceResource(

        @NotBlank @Size(max = 64)
        @Schema(description = "Código configurado en el firmware", example = "esp32-sala-01")
        String code,

        @NotNull
        UUID roomId
) {}
