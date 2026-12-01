package com.pe.cloudapi.monitoring.domain.ports.out;

import com.pe.cloudapi.monitoring.domain.model.valueobjects.RoomMembership;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Quién administra cada coworking (local) y quién se unió a él como miembro.
 *
 * <p>Las cuentas viven en el contexto iam: aquí solo se guardan sus UUID.
 */
public interface SiteAccessRepository {

    /** Locales que administra la cuenta. */
    Set<UUID> siteIdsAdministeredBy(UUID userId);

    /** Hace a la cuenta administradora del local. Repetirlo no es un error. */
    void addAdmin(UUID siteId, UUID userId);

    /** Locales a los que se unió la cuenta como miembro. */
    Set<UUID> siteIdsJoinedBy(UUID userId);

    /** Une la cuenta al local. Repetirlo no es un error. */
    void join(UUID siteId, UUID userId);

    /** Saca la cuenta del local. Si no estaba, no hace nada. */
    void leave(UUID siteId, UUID userId);

    /** Administradores y miembros de esos locales. */
    Set<UUID> peopleOfSites(Collection<UUID> siteIds);

    /** Miembros (no administradores) de esos locales. */
    Set<UUID> membersOfSites(Collection<UUID> siteIds);

    /** La sala que ocupa la cuenta, si ocupa alguna que siga activa. */
    Optional<RoomMembership> roomJoinedBy(UUID userId);

    /**
     * Pone a la cuenta en la sala y la deja como miembro solo del coworking de esa sala:
     * un miembro ocupa una sala a la vez, así que deja la anterior y su coworking.
     */
    void joinRoom(UUID siteId, UUID roomId, UUID userId);

    /** Saca a la cuenta de su sala y del coworking de esa sala. Si no ocupaba ninguna, no hace nada. */
    void leaveRoom(UUID userId);

    /** Qué sala ocupa cada miembro de esos locales. */
    List<RoomMembership> roomMembersOfSites(Collection<UUID> siteIds);
}
