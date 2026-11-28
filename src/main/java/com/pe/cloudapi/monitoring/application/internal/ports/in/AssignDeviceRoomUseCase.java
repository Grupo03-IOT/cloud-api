package com.pe.cloudapi.monitoring.application.internal.ports.in;

import com.pe.cloudapi.monitoring.application.internal.results.DeviceStatus;
import com.pe.cloudapi.monitoring.domain.model.commands.AssignDeviceRoomCommand;

/**
 * Puerto de entrada: mover un dispositivo a otra sala por decisión del
 * administrador.
 */
public interface AssignDeviceRoomUseCase {

    /**
     * @throws com.pe.cloudapi.shared.domain.model.errors.DomainException
     *         {@code MONITORING_DEVICE_NOT_FOUND}, {@code MONITORING_ROOM_NOT_FOUND} o
     *         {@code MONITORING_DEVICE_ALREADY_LINKED} si ya está en otra sala y no
     *         se confirmó el cambio
     */
    DeviceStatus execute(AssignDeviceRoomCommand command);
}
