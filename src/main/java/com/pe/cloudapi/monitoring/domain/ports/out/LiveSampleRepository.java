package com.pe.cloudapi.monitoring.domain.ports.out;

import com.pe.cloudapi.monitoring.domain.model.valueobjects.LiveSample;

import java.util.Optional;
import java.util.UUID;

/** La última muestra en vivo de cada sala. */
public interface LiveSampleRepository {

    /** Guarda la muestra si es más reciente que la que había; una más vieja se ignora. */
    void saveIfNewer(LiveSample sample);

    Optional<LiveSample> findByRoomId(UUID roomId);
}
