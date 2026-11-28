package com.pe.cloudapi.monitoring.application.internal.usecases;

import com.pe.cloudapi.monitoring.application.internal.ports.in.RegisterDeviceUseCase;
import com.pe.cloudapi.monitoring.application.internal.results.DeviceStatus;
import com.pe.cloudapi.monitoring.domain.model.commands.RegisterDeviceCommand;
import com.pe.cloudapi.monitoring.domain.model.entities.Device;
import com.pe.cloudapi.monitoring.domain.model.errors.MonitoringError;
import com.pe.cloudapi.monitoring.domain.ports.out.DeviceRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.RoomRepository;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * Pre-registrar un dispositivo en una sala.
 *
 * <p>La ingesta conserva el alta automática: esto solo permite al administrador
 * adelantarse, y que desde el primer lote la lectura caiga en la sala que él
 * eligió.
 */
@Service
@RequiredArgsConstructor
public class RegisterDeviceUseCaseImpl implements RegisterDeviceUseCase {

    private final DeviceRepository devices;
    private final RoomRepository rooms;

    @Override
    @Transactional
    public DeviceStatus execute(RegisterDeviceCommand command) {
        String code = command.code().trim();
        rooms.findById(command.roomId())
                .orElseThrow(() -> MonitoringError.ROOM_NOT_FOUND.with(command.roomId()));
        if (devices.findByCode(code).isPresent()) {
            throw MonitoringError.DEVICE_CODE_DUPLICATED.with(code);
        }
        Device saved = devices.save(new Device(new RegisterDeviceCommand(code, command.roomId())));
        return new DeviceStatus(saved, saved.isSilentAt(OffsetDateTime.now(ZoneOffset.UTC)));
    }
}
