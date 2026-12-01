package com.pe.cloudapi.monitoring.domain.model.valueobjects;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * La última muestra en vivo de una sala, tal como la tomó el dispositivo hace pocos segundos.
 *
 * <p>No reemplaza al minuto agregado: sirve para que la página muestre el valor
 * actual sin esperar a que el minuto termine.
 *
 * @param roomId     sala
 * @param sampledAt  cuándo la tomó el dispositivo
 * @param receivedAt cuándo llegó al cloud
 * @param laeq       ruido en dB(A), si hay
 * @param tempC      temperatura en °C, si hay
 * @param rhPct      humedad relativa en %, si hay
 * @param movement   si el PIR detectó movimiento, si hay
 * @param distanceCm distancia del sensor ultrasónico, si hay
 */
public record LiveSample(UUID roomId, OffsetDateTime sampledAt, OffsetDateTime receivedAt,
                         Float laeq, Float tempC, Float rhPct, Boolean movement, Float distanceCm) {
}
