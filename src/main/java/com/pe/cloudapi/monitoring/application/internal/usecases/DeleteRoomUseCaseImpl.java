package com.pe.cloudapi.monitoring.application.internal.usecases;

import com.pe.cloudapi.monitoring.application.internal.ports.in.DeleteRoomUseCase;
import com.pe.cloudapi.monitoring.domain.model.entities.Device;
import com.pe.cloudapi.monitoring.domain.model.errors.MonitoringError;
import com.pe.cloudapi.monitoring.domain.ports.out.DeviceRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.RoomRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Borrado lógico: la sala deja de listarse y de consultarse, pero sus lecturas,
 * alertas y reportes se conservan para el historial.
 *
 * <p>Sus dispositivos se borran con ella: un dispositivo sin sala no pertenece a
 * ningún coworking y nadie podría verlo. Su código queda libre para registrarlo
 * en otra sala. Si el Edge sigue reportando, el alta automática vuelve a crear
 * la sala y el dispositivo, como con cualquiera desconocido.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class DeleteRoomUseCaseImpl implements DeleteRoomUseCase {

    private final RoomRepository rooms;
    private final DeviceRepository devices;

    @Override
    public void execute(UUID roomId) {
        rooms.findById(roomId).orElseThrow(() -> MonitoringError.ROOM_NOT_FOUND.with(roomId));
        for (Device device : devices.findAllByRoomId(roomId)) {
            devices.delete(device.getId());
        }
        rooms.delete(roomId);
    }
}
