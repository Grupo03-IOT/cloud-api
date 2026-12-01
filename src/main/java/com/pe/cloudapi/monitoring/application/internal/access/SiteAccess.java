package com.pe.cloudapi.monitoring.application.internal.access;

import com.pe.cloudapi.monitoring.domain.model.errors.MonitoringError;
import com.pe.cloudapi.monitoring.domain.ports.out.DeviceRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.RoomRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.RoomTypeRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.SiteAccessRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Qué coworkings (locales) puede ver la petición en curso.
 *
 * <ul>
 *   <li>Administrador de la plataforma ({@code ROLE_PLATFORM_ADMIN}): todos.</li>
 *   <li>Administrador de coworking ({@code ROLE_ADMIN}): solo los que administra.</li>
 *   <li>Miembros y credenciales de Edge: sin restricción aquí. Los miembros
 *       consultan las salas de todos los coworkings; las credenciales se
 *       limitan a su local con {@link CredentialSite}.</li>
 * </ul>
 *
 * <p>Lo que queda fuera se responde como inexistente (404), sin revelar que
 * existe en otro coworking.
 */
@Component
@RequiredArgsConstructor
public class SiteAccess {

    public static final String PLATFORM_ADMIN = "ROLE_PLATFORM_ADMIN";
    public static final String ADMIN = "ROLE_ADMIN";

    private final SiteAccessRepository access;
    private final RoomRepository rooms;
    private final RoomTypeRepository roomTypes;
    private final DeviceRepository devices;

    /** La cuenta de la petición, si la hace un usuario y no una máquina. */
    public Optional<UUID> currentUserId() {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token) {
            try {
                return Optional.of(UUID.fromString(token.getName()));
            } catch (IllegalArgumentException ex) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    /** Vacío si la petición ve todos los locales; si no, los que puede ver. */
    public Optional<Set<UUID>> restrictedSiteIds() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!(auth instanceof JwtAuthenticationToken)) {
            return Optional.empty();
        }
        Set<String> roles = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).collect(Collectors.toSet());
        if (roles.contains(PLATFORM_ADMIN) || !roles.contains(ADMIN)) {
            return Optional.empty();
        }
        return currentUserId().map(access::siteIdsAdministeredBy).or(() -> Optional.of(Set.of()));
    }

    public boolean canSeeSite(UUID siteId) {
        return restrictedSiteIds().map(ids -> ids.contains(siteId)).orElse(true);
    }

    public void requireSite(UUID siteId) {
        if (siteId != null && !canSeeSite(siteId)) {
            throw MonitoringError.SITE_NOT_FOUND.with(siteId);
        }
    }

    /** Si la sala no existe deja que el caso de uso responda su propio 404. */
    public void requireRoom(UUID roomId) {
        if (roomId == null || restrictedSiteIds().isEmpty()) {
            return;
        }
        rooms.findById(roomId).ifPresent(room -> {
            if (!canSeeSite(room.getSiteId())) {
                throw MonitoringError.ROOM_NOT_FOUND.with(roomId);
            }
        });
    }

    public void requireRoomType(UUID roomTypeId) {
        if (roomTypeId == null || restrictedSiteIds().isEmpty()) {
            return;
        }
        roomTypes.findById(roomTypeId).ifPresent(type -> {
            if (!canSeeSite(type.getSiteId())) {
                throw MonitoringError.ROOM_TYPE_NOT_FOUND.with(roomTypeId);
            }
        });
    }

    public void requireDevice(UUID deviceId) {
        if (deviceId == null || restrictedSiteIds().isEmpty()) {
            return;
        }
        devices.findById(deviceId).ifPresent(device -> {
            if (device.getRoomId() != null && !canSeeRoom(device.getRoomId())) {
                throw MonitoringError.DEVICE_NOT_FOUND.with(deviceId);
            }
        });
    }

    public boolean canSeeRoom(UUID roomId) {
        Optional<Set<UUID>> restricted = restrictedSiteIds();
        if (restricted.isEmpty()) {
            return true;
        }
        return rooms.findById(roomId).map(room -> restricted.get().contains(room.getSiteId())).orElse(false);
    }

    /** Vacío si no hay restricción; si no, las salas de los locales visibles. */
    public Optional<Set<UUID>> restrictedRoomIds() {
        return restrictedSiteIds().map(siteIds -> siteIds.stream()
                .flatMap(siteId -> rooms.findAllBySiteId(siteId).stream())
                .map(room -> room.getId())
                .collect(Collectors.toSet()));
    }

    /** Hace administradora del local a la cuenta que lo creó. */
    public void grantCreator(UUID siteId) {
        currentUserId().ifPresent(userId -> access.addAdmin(siteId, userId));
    }
}
