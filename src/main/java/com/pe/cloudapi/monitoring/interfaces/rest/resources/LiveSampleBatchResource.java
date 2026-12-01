package com.pe.cloudapi.monitoring.interfaces.rest.resources;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Las últimas muestras en vivo que el Edge envía cada pocos segundos, una por sala.
 */
@Schema(description = "Latest live sample of each room, sent by the Edge every few seconds")
public record LiveSampleBatchResource(
        @NotBlank @Size(max = 64)
        @Schema(example = "coworking-lima-centro") String siteCode,
        @NotNull @Size(min = 1, max = 100) List<@Valid @NotNull Sample> samples
) {

    @Schema(description = "One room's latest sample")
    public record Sample(
            @NotBlank @Size(max = 64) @Schema(example = "sala-01") String roomCode,
            @NotNull @Schema(description = "When the device took it") OffsetDateTime ts,
            @DecimalMin("0") @DecimalMax("200") Float laeq,
            @DecimalMin("-40") @DecimalMax("80") Float tempC,
            @DecimalMin("0") @DecimalMax("100") Float rhPct,
            Boolean movement,
            @DecimalMin("0") @DecimalMax("10000") Float distanceCm
    ) {}
}
