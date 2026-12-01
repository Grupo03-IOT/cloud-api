package com.pe.cloudapi.monitoring.interfaces.acl;

import com.pe.cloudapi.monitoring.application.internal.results.RoomContext;
import com.pe.cloudapi.monitoring.application.internal.results.RoomReadings;
import com.pe.cloudapi.monitoring.application.internal.results.RoomSnapshot;

import java.util.List;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * La puerta pública de {@code monitoring} hacia los demás contextos.
 *
 * <p>Este contrato es toda la superficie: lo que no esté declarado aquí, no se expone.
 */
public interface MonitoringContextFacade {

    /**
     * La serie temporal de una sala entre dos instantes, ambos inclusive, con la sala misma.
     *
     * @throws com.pe.cloudapi.shared.domain.model.errors.DomainException
     *         {@code MONITORING_ROOM_NOT_FOUND} si la sala no existe — nunca una lista vacía
     */
    RoomReadings readingsInRange(UUID roomId, OffsetDateTime from, OffsetDateTime to);

    /**
     * Todas las salas conocidas, con su tipo si ya se clasificaron.
     *
     * <p>Las sin clasificar salen igual: quien las consuma decide qué hacer con
     * ellas, y esconderlas haría que una sala recién descubierta pareciera no
     * existir.
     */
    List<RoomSnapshot> rooms();

    /**
     * @throws com.pe.cloudapi.shared.domain.model.errors.DomainException
     *         {@code MONITORING_ROOM_NOT_FOUND} si la sala no existe
     */
    RoomContext room(UUID roomId);

    /**
     * Las salas activas de un local, cada una con su tipo.
     *
     * @throws com.pe.cloudapi.shared.domain.model.errors.DomainException
     *         {@code MONITORING_SITE_NOT_FOUND} si el local no existe
     */
    List<RoomContext> roomsOfSite(UUID siteId);

    /**
     * El id de una sala por el código que maneja el Edge, sin darla de alta.
     *
     * @param siteCode local; puede faltar si solo hay uno registrado
     * @param roomCode código de la sala
     * @throws com.pe.cloudapi.shared.domain.model.errors.DomainException
     *         {@code MONITORING_ROOM_NOT_FOUND} si la sala no existe, o un error
     *         de local si no se puede determinar
     */
    UUID roomIdByCode(String siteCode, String roomCode);

    // ---- Acceso por coworking (ver SiteAccess) ----

    /** Vacío si la petición ve todas las salas; si no, las de sus coworkings. */
    java.util.Optional<java.util.Set<UUID>> visibleRoomIds();

    /** 404 si la sala existe pero pertenece a un coworking que la petición no ve. */
    void requireRoom(UUID roomId);

    /** 404 si el local existe pero la petición no lo ve. */
    void requireSite(UUID siteId);

    /** 404 si el tipo de sala es de un local que la petición no ve. */
    void requireRoomType(UUID roomTypeId);

    /**
     * Vacío si la petición ve a todas las cuentas (plataforma); si no, los
     * administradores y miembros de sus coworkings.
     */
    java.util.Optional<java.util.Set<UUID>> visibleUserIds();

    /** Si la petición puede activar o desactivar a ese miembro. */
    boolean canManageMember(UUID userId);

    /** Vacío si la petición ve todos los locales; si no, los códigos que ve. */
    java.util.Optional<java.util.Set<String>> visibleSiteCodes();

    /** Si existe un local con ese código que la petición puede ver. */
    boolean canUseSiteCode(String siteCode);

    /** El código del local de la credencial de Edge de la petición, si está atada. */
    java.util.Optional<String> credentialSiteCode();

    /** El id del local de la credencial de Edge de la petición, si está atada. */
    java.util.Optional<UUID> credentialSiteId();

    /** El local con el que trabaja el Edge: el de su credencial atada, o el que pide. */
    String effectiveSiteCode(String requested);
}
