package com.pe.cloudapi.monitoring.domain.ports.out;

import java.util.Collection;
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
}
