package com.pe.cloudapi.monitoring.application.internal.usecases;

import com.pe.cloudapi.monitoring.application.internal.ports.in.ListDevicesUseCase;
import com.pe.cloudapi.monitoring.application.internal.results.DeviceStatus;
import com.pe.cloudapi.monitoring.domain.model.entities.Device;
import com.pe.cloudapi.monitoring.domain.model.queries.ListDevicesQuery;
import com.pe.cloudapi.monitoring.domain.model.aggregates.Room;
import com.pe.cloudapi.monitoring.domain.model.errors.MonitoringError;
import com.pe.cloudapi.monitoring.domain.ports.out.DeviceRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.RoomRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.SiteRepository;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Listar los dispositivos con su estado, derivado al consultar de su último lote.
 *
 * <p>Se puede filtrar por sala, por local o por ambos. Un local que no existe
 * es un 404, no una lista vacía: el cliente se equivocó de identificador.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ListDevicesUseCaseImpl implements ListDevicesUseCase {

    private final DeviceRepository devices;
    private final SiteRepository sites;
    private final RoomRepository rooms;

    @Override
    public List<DeviceStatus> execute(ListDevicesQuery query) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        List<Device> found = query.roomId() == null
                ? devices.findAll()
                : devices.findAllByRoomId(query.roomId());
        if (query.siteId() != null) {
            sites.findById(query.siteId())
                    .orElseThrow(() -> MonitoringError.SITE_NOT_FOUND.with(query.siteId()));
            Set<UUID> roomIds = rooms.findAllBySiteId(query.siteId()).stream()
                    .map(Room::getId)
                    .collect(Collectors.toSet());
            found = found.stream().filter(device -> roomIds.contains(device.getRoomId())).toList();
        }
        return found.stream()
                .map(device -> new DeviceStatus(device, device.isSilentAt(now)))
                .toList();
    }
}
