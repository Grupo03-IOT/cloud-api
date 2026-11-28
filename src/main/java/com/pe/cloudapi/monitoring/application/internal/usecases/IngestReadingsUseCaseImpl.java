package com.pe.cloudapi.monitoring.application.internal.usecases;

import com.pe.cloudapi.monitoring.application.internal.ports.in.IngestReadingsUseCase;
import com.pe.cloudapi.monitoring.application.internal.results.IngestResult;
import com.pe.cloudapi.monitoring.domain.model.aggregates.Room;
import com.pe.cloudapi.monitoring.domain.model.aggregates.RoomReading;
import com.pe.cloudapi.monitoring.domain.model.aggregates.Site;
import com.pe.cloudapi.monitoring.domain.model.commands.CreateRoomCommand;
import com.pe.cloudapi.monitoring.domain.model.commands.IngestReadingsCommand;
import com.pe.cloudapi.monitoring.domain.model.commands.RegisterDeviceCommand;
import com.pe.cloudapi.monitoring.domain.model.commands.SyncDeviceStateCommand;
import com.pe.cloudapi.monitoring.domain.model.entities.Device;
import com.pe.cloudapi.monitoring.domain.model.errors.MonitoringError;
import com.pe.cloudapi.monitoring.domain.ports.out.DeviceRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.RoomReadingRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.RoomRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.SiteRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Guardar el lote de lecturas que sube el Edge.
 *
 * <p>Cuatro responsabilidades que no son evidentes leyendo el controlador:
 *
 * <ol>
 *   <li><strong>Actualizar por sala y minuto.</strong> El Edge reintenta y
 *       recalcula minutos con lotes tardios. El bloqueo del local serializa
 *       esas escrituras y las nuevas altas dentro de la transaccion.</li>
 *   <li><strong>Autoprovisionar.</strong> El Edge manda códigos de sala sin
 *       haber registrado las salas previamente. Sala y dispositivo se dan de
 *       alta la primera vez que aparecen; el local debe existir.</li>
 *   <li><strong>Reflejar el estado del dispositivo,</strong> sin recalcular sus
 *       contadores: el cloud no ve la secuencia completa de lotes.</li>
 *   <li><strong>Respetar la sala del dispositivo.</strong> Si el dispositivo ya
 *       existe con sala asignada (alta automática previa o decisión del
 *       administrador), la lectura se guarda en esa sala y la ingesta no la
 *       reescribe.</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IngestReadingsUseCaseImpl implements IngestReadingsUseCase {

    private final SiteRepository sites;
    private final RoomRepository rooms;
    private final DeviceRepository devices;
    private final RoomReadingRepository readings;

    @Override
    @Transactional
    public IngestResult execute(IngestReadingsCommand command) {
        UUID siteId = resolveSite(command.siteCode());
        sites.lockById(siteId);
        int inserted = 0;
        int updated = 0;

        for (IngestReadingsCommand.Reading reading : command.readings()) {
            Device known = findDevice(reading.device());
            // Si el administrador ya ubicó al dispositivo, esa sala manda: la
            // lectura se guarda en ella y la ingesta no la reescribe. Un
            // dispositivo nuevo sigue el camino de siempre, por el código de sala.
            UUID roomId = known != null && known.getRoomId() != null
                    ? known.getRoomId()
                    : resolveRoom(siteId, reading.roomCode());
            syncDevice(reading.device(), known, roomId);

            var existing = readings.findByRoomIdAndTs(roomId, reading.ts());
            RoomReading replacement = new RoomReading(reading.toRecordCommand(roomId));
            if (existing.isPresent()) {
                // El Edge recalcula el minuto cuando llegan lotes tardios.
                // Conservar su identidad y reemplazar las metricas del minuto.
                readings.save(replacement.toBuilder().id(existing.get().getId()).build());
                updated++;
                continue;
            }

            readings.save(replacement);
            inserted++;
        }

        return new IngestResult(command.readings().size(), inserted, updated);
    }

    /**
     * Resuelve el local declarado por el Edge. Un cliente anterior puede
     * omitirlo solo cuando existe exactamente un local.
     *
     * <p>No lo crea si no existe: dar de alta un local es una decisión de
     * negocio, y este caso de uso solo guarda lecturas. Inventarse uno haría
     * que el sistema se autoprovisionara con datos que nadie decidió, y que
     * quedaría un local llamado «Coworking» que nadie sabe de dónde salió.
     *
     * <p>Se falla en voz alta, que es recuperable, en vez de continuar con un
     * dato inventado, que no lo es.
     */
    private UUID resolveSite(String siteCode) {
        if (siteCode != null && !siteCode.isBlank()) {
            return sites.findByCode(siteCode).map(Site::getId)
                    .orElseThrow(() -> MonitoringError.SITE_NOT_FOUND.with(siteCode));
        }
        var available = sites.findAll();
        if (available.isEmpty()) throw MonitoringError.NO_SITE_AVAILABLE.with();
        if (available.size() > 1) throw MonitoringError.SITE_CODE_REQUIRED.with();
        return available.getFirst().getId();
    }

    /**
     * Resuelve el código de sala que trae el firmware, dándola de alta sin
     * clasificar si es la primera vez que aparece.
     */
    private UUID resolveRoom(UUID siteId, String roomCode) {
        return rooms.findBySiteIdAndCode(siteId, roomCode)
                .map(Room::getId)
                .orElseGet(() -> {
                    log.info("Sala desconocida '{}': alta automática, sin clasificar", roomCode);
                    Room created = rooms.save(new Room(
                            CreateRoomCommand.autoRegistered(siteId, roomCode)));
                    return created.getId();
                });
    }

    /**
     * El dispositivo ya registrado que declara la lectura, o nulo si no declara
     * ninguno o es la primera vez que aparece.
     */
    private Device findDevice(IngestReadingsCommand.Reading.Device input) {
        if (input == null || input.code() == null || input.code().isBlank()) {
            return null;
        }
        return devices.findByCode(input.code()).orElse(null);
    }

    /**
     * Refleja el estado del dispositivo que reporta por la sala. No hace nada
     * si la lectura no lo declara.
     *
     * @param known el dispositivo ya registrado, o nulo si es nuevo
     */
    private void syncDevice(IngestReadingsCommand.Reading.Device input, Device known, UUID roomId) {
        if (input == null || input.code() == null || input.code().isBlank()) {
            return;
        }
        SyncDeviceStateCommand command = new SyncDeviceStateCommand(
                input.code(),
                roomId,
                input.fwVersion(),
                input.lastSeen(),
                input.lastSeq(),
                input.lostBatches() == null ? 0L : input.lostBatches());

        Device device = known != null ? known : newDevice(command, roomId);
        device.handle(command);
        devices.save(device);
    }

    private Device newDevice(SyncDeviceStateCommand command, UUID roomId) {
        log.info("Dispositivo desconocido '{}': alta automática", command.code());
        return new Device(new RegisterDeviceCommand(command.code(), roomId));
    }
}
