package com.pe.cloudapi.monitoring.application.internal.access;

import com.pe.cloudapi.monitoring.domain.model.errors.MonitoringError;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

/**
 * El local al que está atada la credencial de Edge de la petición.
 *
 * <p>El filtro de API key añade la autoridad {@code SITE_<código>} cuando la
 * credencial tiene local. Las credenciales anteriores, sin local, siguen
 * pudiendo escribir en cualquiera hasta que se reemplacen.
 */
public final class CredentialSite {

    public static final String AUTHORITY_PREFIX = "SITE_";

    private CredentialSite() {
    }

    /** El código del local de la credencial, si la petición viene de una credencial atada. */
    public static Optional<String> boundSiteCode() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return Optional.empty();
        }
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.startsWith(AUTHORITY_PREFIX))
                .map(authority -> authority.substring(AUTHORITY_PREFIX.length()))
                .findFirst();
    }

    /**
     * El local con el que debe trabajar la petición: el de la credencial si
     * está atada (y el pedido no la contradice) o el que pide el Edge.
     */
    public static String effectiveSiteCode(String requested) {
        Optional<String> bound = boundSiteCode();
        if (bound.isEmpty()) {
            return requested;
        }
        if (requested != null && !requested.isBlank() && !requested.equalsIgnoreCase(bound.get())) {
            throw MonitoringError.CREDENTIAL_SITE_MISMATCH.with(requested);
        }
        return bound.get();
    }
}
