package com.pe.cloudapi.monitoring.application.internal.ports.in;

import com.pe.cloudapi.monitoring.application.internal.results.DeviceStatus;
import com.pe.cloudapi.monitoring.domain.model.commands.RegisterDeviceCommand;

/**
 * Puerto de entrada: pre-registrar un dispositivo en una sala, antes de que
 * reporte por primera vez.
 */
public interface RegisterDeviceUseCase {

    /**
     * @throws com.pe.cloudapi.shared.domain.model.errors.DomainException
     *         {@code MONITORING_ROOM_NOT_FOUND} o {@code MONITORING_DEVICE_CODE_DUPLICATED}
     */
    DeviceStatus execute(RegisterDeviceCommand command);
}
