package com.pe.cloudapi.monitoring.application.internal.ports.in;

import com.pe.cloudapi.monitoring.application.internal.results.RoomSnapshot;
import com.pe.cloudapi.monitoring.domain.model.commands.RegisterRoomCommand;

/**
 * Puerto de entrada: dar de alta una sala desde la administración.
 */
public interface CreateRoomUseCase {

    /**
     * @throws com.pe.cloudapi.shared.domain.model.errors.DomainException
     *         {@code MONITORING_SITE_NOT_FOUND}, {@code MONITORING_ROOM_NAME_DUPLICATED},
     *         {@code MONITORING_ROOM_CODE_ALREADY_USED}, {@code MONITORING_ROOM_CODE_INVALID},
     *         {@code MONITORING_ROOM_TYPE_NOT_FOUND} o {@code MONITORING_ROOM_TYPE_FROM_ANOTHER_SITE}
     */
    RoomSnapshot execute(RegisterRoomCommand command);
}
