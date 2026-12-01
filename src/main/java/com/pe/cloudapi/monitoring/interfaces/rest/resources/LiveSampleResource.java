package com.pe.cloudapi.monitoring.interfaces.rest.resources;

import com.pe.cloudapi.monitoring.domain.model.valueobjects.LiveSample;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * La última muestra en vivo de una sala. {@code ageSeconds} se mide con el reloj
 * del cloud desde que llegó, así no depende del reloj del navegador ni del dispositivo.
 */
@Schema(description = "Latest live sample of a room")
public record LiveSampleResource(UUID roomId, OffsetDateTime sampledAt, OffsetDateTime receivedAt, long ageSeconds,
                                 Float laeq, Float tempC, Float rhPct, Boolean movement, Float distanceCm) {

    public static LiveSampleResource of(LiveSample sample, OffsetDateTime now) {
        long age = Math.max(0, Duration.between(sample.receivedAt(), now).toSeconds());
        return new LiveSampleResource(sample.roomId(), sample.sampledAt(), sample.receivedAt(), age,
                sample.laeq(), sample.tempC(), sample.rhPct(), sample.movement(), sample.distanceCm());
    }
}
