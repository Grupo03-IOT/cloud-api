package com.pe.cloudapi.monitoring.interfaces.rest;

import com.pe.cloudapi.monitoring.application.internal.access.SiteAccess;
import com.pe.cloudapi.monitoring.domain.model.aggregates.Room;
import com.pe.cloudapi.monitoring.domain.model.valueobjects.RoomMembership;
import com.pe.cloudapi.monitoring.domain.ports.out.RoomRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.SiteAccessRepository;
import com.pe.cloudapi.support.WebLayerTestConfiguration;
import com.pe.cloudapi.support.WebLayerTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = RoomMembershipController.class)
@ContextConfiguration(classes = WebLayerTestConfiguration.class)
@Import(RoomMembershipController.class)
@DisplayName("Room membership: a member occupies one room and, with it, its coworking")
class RoomMembershipControllerTest extends WebLayerTestSupport {

    @MockitoBean private RoomRepository rooms;
    @Autowired private SiteAccess siteAccess;
    @Autowired private SiteAccessRepository access;

    private final UUID memberId = UUID.randomUUID();
    private final UUID siteId = UUID.randomUUID();

    @BeforeEach
    void signedInMember() {
        Mockito.reset(access);
        when(siteAccess.currentUserId()).thenReturn(Optional.of(memberId));
    }

    @Test
    @DisplayName("200: joining a room returns the room and its coworking")
    void joinRoom() throws Exception {
        Room room = Room.builder().id(UUID.randomUUID()).siteId(siteId).code("sala-01").displayName("Sala 01").active(true).build();
        when(rooms.findById(room.getId())).thenReturn(Optional.of(room));
        when(access.roomJoinedBy(memberId)).thenReturn(Optional.of(
                new RoomMembership(memberId, room.getId(), siteId, OffsetDateTime.now())));

        mockMvc.perform(post("/api/v1/rooms/{id}/membership", room.getId()).with(member()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.room_id").value(room.getId().toString()))
                .andExpect(jsonPath("$.site_id").value(siteId.toString()));
        verify(access).joinRoom(siteId, room.getId(), memberId);
    }

    @Test
    @DisplayName("404: the room does not exist")
    void unknownRoom() throws Exception {
        UUID roomId = UUID.randomUUID();
        when(rooms.findById(roomId)).thenReturn(Optional.empty());

        mockMvc.perform(post("/api/v1/rooms/{id}/membership", roomId).with(member()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MONITORING_ROOM_NOT_FOUND"));
        verify(access, never()).joinRoom(any(), any(), any());
    }

    @Test
    @DisplayName("204: the member occupies no room")
    void noRoom() throws Exception {
        when(access.roomJoinedBy(memberId)).thenReturn(Optional.empty());
        mockMvc.perform(get("/api/v1/rooms/joined").with(member())).andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("204: leaving the room")
    void leave() throws Exception {
        mockMvc.perform(delete("/api/v1/rooms/membership").with(member())).andExpect(status().isNoContent());
        verify(access).leaveRoom(memberId);
    }

    @Test
    @DisplayName("200: an administrator sees the room of each member of their coworkings; 403 for members")
    void administratorList() throws Exception {
        UUID roomId = UUID.randomUUID();
        when(siteAccess.restrictedSiteIds()).thenReturn(Optional.of(Set.of(siteId)));
        when(access.roomMembersOfSites(Set.of(siteId))).thenReturn(List.of(
                new RoomMembership(memberId, roomId, siteId, OffsetDateTime.now())));

        mockMvc.perform(get("/api/v1/rooms/members").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].user_id").value(memberId.toString()))
                .andExpect(jsonPath("$[0].room_id").value(roomId.toString()));
        mockMvc.perform(get("/api/v1/rooms/members").with(member())).andExpect(status().isForbidden());
    }
}
