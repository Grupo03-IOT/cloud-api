package com.pe.cloudapi.monitoring.application.internal.usecases;

import com.pe.cloudapi.monitoring.application.internal.ports.in.CreateRoomUseCase;
import com.pe.cloudapi.monitoring.application.internal.results.RoomSnapshot;
import com.pe.cloudapi.monitoring.domain.model.aggregates.Room;
import com.pe.cloudapi.monitoring.domain.model.aggregates.RoomType;
import com.pe.cloudapi.monitoring.domain.model.commands.RegisterRoomCommand;
import com.pe.cloudapi.monitoring.domain.model.errors.MonitoringError;
import com.pe.cloudapi.monitoring.domain.ports.out.RoomRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.RoomTypeRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.SiteRepository;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;

/**
 * Dar de alta una sala desde la administración.
 *
 * <p>El nombre no puede repetirse dentro del local, sin distinguir mayúsculas:
 * la base no lo garantiza, así que depende de esta comprobación. El bloqueo del
 * local la serializa con la ingesta y con otras altas, que son quienes
 * podrían crear una sala a la vez.
 *
 * <p>Sin tipo, la sala nace igual que una autoregistrada: sin clasificar y por
 * tanto con los umbrales por defecto, hasta que se le asigne uno.
 */
@Service
@RequiredArgsConstructor
public class CreateRoomUseCaseImpl implements CreateRoomUseCase {

    private final SiteRepository sites;
    private final RoomRepository rooms;
    private final RoomTypeRepository roomTypes;

    @Override
    @Transactional
    public RoomSnapshot execute(RegisterRoomCommand command) {
        sites.findById(command.siteId())
                .orElseThrow(() -> MonitoringError.SITE_NOT_FOUND.with(command.siteId()));
        sites.lockById(command.siteId());

        String name = command.displayName().trim();
        boolean duplicated = rooms.findAllBySiteId(command.siteId()).stream()
                .anyMatch(room -> room.getDisplayName() != null
                        && room.getDisplayName().trim().equalsIgnoreCase(name));
        if (duplicated) {
            throw MonitoringError.ROOM_NAME_DUPLICATED.with(command.siteId(), name);
        }

        String code = command.code() == null || command.code().isBlank()
                ? slugOf(name)
                : command.code().trim();
        if (code.isEmpty()) {
            throw MonitoringError.ROOM_CODE_INVALID.with(name);
        }
        if (rooms.findBySiteIdAndCode(command.siteId(), code).isPresent()) {
            throw MonitoringError.ROOM_CODE_ALREADY_USED.with(command.siteId(), code);
        }

        Optional<RoomType> roomType = Optional.empty();
        if (command.roomTypeId() != null) {
            RoomType type = roomTypes.findById(command.roomTypeId())
                    .orElseThrow(() -> MonitoringError.ROOM_TYPE_NOT_FOUND.with(command.roomTypeId()));
            if (!type.getSiteId().equals(command.siteId())) {
                throw MonitoringError.ROOM_TYPE_FROM_ANOTHER_SITE.with(command.roomTypeId(), name);
            }
            roomType = Optional.of(type);
        }

        Room created = rooms.save(Room.register(new RegisterRoomCommand(
                command.siteId(), name, command.code(), command.roomTypeId(), command.capacity()), code));
        return new RoomSnapshot(created, Optional.empty(), roomType);
    }

    /** {@code "Sala Reuniones 1"} pasa a {@code "sala-reuniones-1"}. */
    static String slugOf(String name) {
        String plain = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return plain.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
    }
}
