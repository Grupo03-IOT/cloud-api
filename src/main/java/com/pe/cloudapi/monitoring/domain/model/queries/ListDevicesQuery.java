package com.pe.cloudapi.monitoring.domain.model.queries;

import java.util.UUID;

/**
 * Los dispositivos, todos, los de una sala o los de un local.
 *
 * @param roomId nulo para no filtrar por sala
 * @param siteId nulo para no filtrar por local
 */
public record ListDevicesQuery(UUID roomId, UUID siteId) {

    public ListDevicesQuery(UUID roomId) {
        this(roomId, null);
    }
}
