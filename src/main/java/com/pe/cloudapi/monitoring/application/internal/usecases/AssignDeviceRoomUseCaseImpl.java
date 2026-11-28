package com.pe.cloudapi.monitoring.application.internal.usecases;

import com.pe.cloudapi.monitoring.application.internal.ports.in.AssignDeviceRoomUseCase;
import com.pe.cloudapi.monitoring.application.internal.results.DeviceStatus;
import com.pe.cloudapi.monitoring.domain.model.aggregates.Room;
import com.pe.cloudapi.monitoring.domain.model.commands.AssignDeviceRoomCommand;
import com.pe.cloudapi.monitoring.domain.model.entities.Device;
import com.pe.cloudapi.monitoring.domain.model.errors.MonitoringError;
import com.pe.cloudapi.monitoring.domain.ports.out.DeviceRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.RoomRepository;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;

/**
 * Mover un dispositivo a otra sala.
 *
 * <p>Si ya está enlazado a una sala distinta, el cambio solo procede con
 * confirmación expresa: un dispositivo mal movido deja de alimentar a la sala
 * que sí lo necesitaba. Sin confirmación se responde con la sala actual para que
 * quien llama pueda avisar al administrador.
 */
@Service
@RequiredArgsConstructor
public class AssignDeviceRoomUseCaseImpl implements AssignDeviceRoomUseCase {

    private final DeviceRepository devices;
    private final RoomRepository rooms;

    @Override
    @Transactional
    public DeviceStatus execute(AssignDeviceRoomCommand command) {
        Device device = devices.findById(command.deviceId())
                .orElseThrow(() -> MonitoringError.DEVICE_NOT_FOUND.with(command.deviceId()));
        Room target = rooms.findById(command.roomId())
                .orElseThrow(() -> MonitoringError.ROOM_NOT_FOUND.with(command.roomId()));

        boolean linkedElsewhere = device.getRoomId() != null
                && !device.getRoomId().equals(target.getId());
        if (linkedElsewhere && !command.confirmReassign()) {
            String currentCode = rooms.findById(device.getRoomId()).map(Room::getCode).orElse(null);
            Map<String, Object> context = new java.util.LinkedHashMap<>();
            context.put("current_room_id", device.getRoomId());
            context.put("current_room_code", currentCode);
            throw MonitoringError.DEVICE_ALREADY_LINKED
                    .with(device.getCode(), currentCode == null ? device.getRoomId() : currentCode)
                    .withContext(context);
        }

        device.assignTo(target.getId());
        Device saved = devices.save(device);
        return new DeviceStatus(saved, saved.isSilentAt(OffsetDateTime.now(ZoneOffset.UTC)));
    }
}
