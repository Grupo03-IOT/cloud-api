package com.pe.cloudapi.monitoring.application.internal.access;

import com.pe.cloudapi.monitoring.domain.model.aggregates.Room;
import com.pe.cloudapi.monitoring.domain.ports.out.DeviceRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.RoomRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.RoomTypeRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.SiteAccessRepository;
import com.pe.cloudapi.shared.domain.model.errors.DomainException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("Acceso por coworking")
class SiteAccessTest {

    private final SiteAccessRepository access = mock(SiteAccessRepository.class);
    private final RoomRepository rooms = mock(RoomRepository.class);
    private final SiteAccess siteAccess = new SiteAccess(access, rooms,
            mock(RoomTypeRepository.class), mock(DeviceRepository.class));

    private final UUID userId = UUID.randomUUID();
    private final UUID ownSite = UUID.randomUUID();
    private final UUID otherSite = UUID.randomUUID();

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private void signIn(String... roles) {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject(userId.toString())
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        var authorities = java.util.Arrays.stream(roles).map(SimpleGrantedAuthority::new).toList();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, authorities));
    }

    @Test
    @DisplayName("Un administrador de coworking nuevo no ve ningún local")
    void newCoworkingAdminSeesNothing() {
        signIn("ROLE_ADMIN");
        when(access.siteIdsAdministeredBy(userId)).thenReturn(Set.of());
        assertThat(siteAccess.restrictedSiteIds()).contains(Set.of());
        assertThat(siteAccess.canSeeSite(otherSite)).isFalse();
    }

    @Test
    @DisplayName("Un administrador de coworking ve solo sus locales y no las salas de otros")
    void coworkingAdminSeesOnlyOwnSites() {
        signIn("ROLE_ADMIN");
        when(access.siteIdsAdministeredBy(userId)).thenReturn(Set.of(ownSite));
        UUID foreignRoom = UUID.randomUUID();
        when(rooms.findById(foreignRoom)).thenReturn(Optional.of(
                Room.builder().id(foreignRoom).siteId(otherSite).code("sala-01").build()));

        assertThat(siteAccess.canSeeSite(ownSite)).isTrue();
        assertThat(siteAccess.canSeeSite(otherSite)).isFalse();
        assertThatThrownBy(() -> siteAccess.requireRoom(foreignRoom))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining(foreignRoom.toString());
    }

    @Test
    @DisplayName("El administrador de la plataforma y los miembros ven todos los locales")
    void platformAdminAndMembersAreUnrestricted() {
        signIn("ROLE_ADMIN", "ROLE_PLATFORM_ADMIN");
        assertThat(siteAccess.restrictedSiteIds()).isEmpty();
        signIn("ROLE_MEMBER");
        assertThat(siteAccess.restrictedSiteIds()).isEmpty();
    }

    @Test
    @DisplayName("Una credencial atada a un local no puede escribir en otro")
    void boundCredentialStaysInItsSite() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "edge-lima", null, List.of(new SimpleGrantedAuthority("SCOPE_readings:write"),
                new SimpleGrantedAuthority("SITE_coworking-lima"))));

        assertThat(CredentialSite.effectiveSiteCode(null)).isEqualTo("coworking-lima");
        assertThat(CredentialSite.effectiveSiteCode("Coworking-Lima")).isEqualTo("coworking-lima");
        assertThatThrownBy(() -> CredentialSite.effectiveSiteCode("otro-coworking"))
                .isInstanceOf(DomainException.class);
    }

    @Test
    @DisplayName("Una credencial anterior, sin local, sigue enviando al local que pida")
    void legacyCredentialKeepsWorking() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "edge-antiguo", null, List.of(new SimpleGrantedAuthority("SCOPE_readings:write"))));
        assertThat(CredentialSite.effectiveSiteCode("site-1")).isEqualTo("site-1");
    }
}
