package com.pe.cloudapi.monitoring.infrastructure.persistence.jdbc;

import com.pe.cloudapi.monitoring.domain.model.aggregates.Room;
import com.pe.cloudapi.monitoring.domain.model.aggregates.Site;
import com.pe.cloudapi.monitoring.domain.model.commands.CreateSiteCommand;
import com.pe.cloudapi.monitoring.domain.model.commands.CreateRoomCommand;
import com.pe.cloudapi.monitoring.domain.model.valueobjects.RoomMembership;
import com.pe.cloudapi.monitoring.domain.ports.out.RoomRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.SiteAccessRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.SiteRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Un miembro ocupa una sala a la vez y, con ella, pertenece solo al coworking de esa sala.
 */
@SpringBootTest
@Transactional
@DisplayName("Room membership on PostgreSQL")
class RoomMembershipIntegrationTest {

    @Autowired SiteAccessRepository access;
    @Autowired SiteRepository sites;
    @Autowired RoomRepository rooms;
    @PersistenceContext EntityManager entityManager;

    @Test
    @DisplayName("joining a room makes the member part of its coworking; switching rooms moves them")
    void oneRoomAtATime() {
        Site lima = site("lima");
        Site cusco = site("cusco");
        Room limaA = room(lima, "sala-a");
        Room limaB = room(lima, "sala-b");
        Room cuscoA = room(cusco, "sala-a");
        UUID member = UUID.randomUUID();

        access.joinRoom(lima.getId(), limaA.getId(), member);
        assertThat(access.roomJoinedBy(member)).get()
                .extracting(RoomMembership::roomId, RoomMembership::siteId)
                .containsExactly(limaA.getId(), lima.getId());
        assertThat(access.siteIdsJoinedBy(member)).containsExactly(lima.getId());

        // Otra sala del mismo coworking: sigue en el coworking, cambia de sala.
        access.joinRoom(lima.getId(), limaB.getId(), member);
        assertThat(access.roomJoinedBy(member)).get().extracting(RoomMembership::roomId).isEqualTo(limaB.getId());
        assertThat(access.siteIdsJoinedBy(member)).containsExactly(lima.getId());

        // Una sala de otro coworking: deja el anterior.
        access.joinRoom(cusco.getId(), cuscoA.getId(), member);
        assertThat(access.roomJoinedBy(member)).get().extracting(RoomMembership::roomId).isEqualTo(cuscoA.getId());
        assertThat(access.siteIdsJoinedBy(member)).containsExactly(cusco.getId());
        assertThat(access.membersOfSites(List.of(lima.getId()))).doesNotContain(member);
        assertThat(access.membersOfSites(List.of(cusco.getId()))).contains(member);
    }

    @Test
    @DisplayName("the administrator sees which room each member of their coworkings occupies")
    void administratorSeesRooms() {
        Site lima = site("lima");
        Site cusco = site("cusco");
        Room limaA = room(lima, "sala-a");
        Room cuscoA = room(cusco, "sala-a");
        UUID ana = UUID.randomUUID();
        UUID bruno = UUID.randomUUID();
        access.joinRoom(lima.getId(), limaA.getId(), ana);
        access.joinRoom(cusco.getId(), cuscoA.getId(), bruno);

        assertThat(access.roomMembersOfSites(List.of(lima.getId())))
                .extracting(RoomMembership::userId, RoomMembership::roomId)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(ana, limaA.getId()));
        assertThat(access.roomMembersOfSites(List.of())).isEmpty();
    }

    @Test
    @DisplayName("leaving the room also leaves its coworking; leaving the coworking also leaves its room")
    void leaving() {
        Site lima = site("lima");
        Room limaA = room(lima, "sala-a");
        UUID member = UUID.randomUUID();

        access.joinRoom(lima.getId(), limaA.getId(), member);
        access.leaveRoom(member);
        assertThat(access.roomJoinedBy(member)).isEmpty();
        assertThat(access.siteIdsJoinedBy(member)).isEmpty();
        access.leaveRoom(member);

        access.joinRoom(lima.getId(), limaA.getId(), member);
        access.leave(lima.getId(), member);
        assertThat(access.roomJoinedBy(member)).isEmpty();
        assertThat(access.siteIdsJoinedBy(member)).isEmpty();
    }

    private Site site(String name) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        return sites.save(new Site(new CreateSiteCommand(name + "-" + suffix, "Coworking " + name, "Av. Test 1", "America/Lima")));
    }

    private Room room(Site site, String code) {
        Room room = rooms.save(new Room(new CreateRoomCommand(site.getId(), code, code)));
        // Las consultas JDBC del repositorio no ven lo que JPA aún no escribió.
        entityManager.flush();
        return room;
    }
}
