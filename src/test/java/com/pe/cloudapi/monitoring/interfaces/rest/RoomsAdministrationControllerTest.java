package com.pe.cloudapi.monitoring.interfaces.rest;

import com.pe.cloudapi.monitoring.application.internal.ports.in.ClassifyRoomUseCase;
import com.pe.cloudapi.monitoring.application.internal.ports.in.CreateRoomUseCase;
import com.pe.cloudapi.monitoring.application.internal.ports.in.GetLatestReadingUseCase;
import com.pe.cloudapi.monitoring.application.internal.ports.in.GetReadingsInRangeUseCase;
import com.pe.cloudapi.monitoring.application.internal.ports.in.GetRoomUseCase;
import com.pe.cloudapi.monitoring.application.internal.ports.in.ListRoomsUseCase;
import com.pe.cloudapi.monitoring.application.internal.ports.in.ListUnclassifiedRoomsUseCase;
import com.pe.cloudapi.monitoring.application.internal.results.RoomSnapshot;
import com.pe.cloudapi.monitoring.domain.model.aggregates.Room;
import com.pe.cloudapi.monitoring.domain.model.commands.ClassifyRoomCommand;
import com.pe.cloudapi.monitoring.domain.model.commands.RegisterRoomCommand;
import com.pe.cloudapi.monitoring.domain.model.errors.MonitoringError;
import com.pe.cloudapi.monitoring.interfaces.rest.transform.ReadingResourceAssemblerFromDomain;
import com.pe.cloudapi.monitoring.interfaces.rest.transform.RoomResourceAssembler;
import com.pe.cloudapi.support.WebLayerTestConfiguration;
import com.pe.cloudapi.support.WebLayerTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = RoomsController.class)
@ContextConfiguration(classes = WebLayerTestConfiguration.class)
@Import({RoomsController.class, RoomResourceAssembler.class, ReadingResourceAssemblerFromDomain.class})
@DisplayName("US11/TS8 - POST /api/v1/rooms and PATCH /api/v1/rooms/{id}")
class RoomsAdministrationControllerTest extends WebLayerTestSupport {

    @MockitoBean private ListRoomsUseCase listRooms;
    @MockitoBean private com.pe.cloudapi.monitoring.application.internal.ports.in.DeleteRoomUseCase deleteRoom;
    @MockitoBean private ListUnclassifiedRoomsUseCase listUnclassified;
    @MockitoBean private GetRoomUseCase getRoom;
    @MockitoBean private GetReadingsInRangeUseCase getReadings;
    @MockitoBean private GetLatestReadingUseCase getLatest;
    @MockitoBean private ClassifyRoomUseCase classifyRoom;
    @MockitoBean private CreateRoomUseCase createRoom;

    private final UUID siteId = UUID.randomUUID();
    private final UUID roomId = UUID.randomUUID();

    private String body(String name) {
        return "{\"site_id\":\"" + siteId + "\",\"display_name\":\"" + name + "\"}";
    }

    private RoomSnapshot snapshot(Integer capacity) {
        return new RoomSnapshot(Room.builder().id(roomId).siteId(siteId).code("meeting-room-1")
                .displayName("Meeting room 1").capacity(capacity).active(true).build(),
                Optional.empty(), Optional.empty());
    }

    @Test
    @DisplayName("201: an administrator creates an unclassified room; the code is derived by the use case")
    void adminCreatesRoom() throws Exception {
        when(createRoom.execute(any())).thenReturn(snapshot(null));

        mockMvc.perform(post("/api/v1/rooms").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content(body("Meeting room 1")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(roomId.toString()))
                .andExpect(jsonPath("$.code").value("meeting-room-1"))
                .andExpect(jsonPath("$.classified").value(false));

        ArgumentCaptor<RegisterRoomCommand> command = ArgumentCaptor.forClass(RegisterRoomCommand.class);
        verify(createRoom).execute(command.capture());
        assertEquals(siteId, command.getValue().siteId());
        assertNull(command.getValue().code());
    }

    @Test
    @DisplayName("400: display_name is required")
    void nameIsRequired() throws Exception {
        mockMvc.perform(post("/api/v1/rooms").with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"site_id\":\"" + siteId + "\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(createRoom);
    }

    @Test
    @DisplayName("400: capacity outside 1..500 is rejected with its own code")
    void capacityOutOfRange() throws Exception {
        mockMvc.perform(post("/api/v1/rooms").with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"site_id\":\"" + siteId + "\",\"display_name\":\"A\",\"capacity\":501}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("MONITORING_ROOM_CAPACITY_OUT_OF_RANGE"));
    }

    @Test
    @DisplayName("401: no token")
    void anonymousIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/rooms")
                        .contentType(MediaType.APPLICATION_JSON).content(body("A")))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(createRoom);
    }

    @Test
    @DisplayName("403: a MEMBER cannot create rooms")
    void memberIsForbidden() throws Exception {
        mockMvc.perform(post("/api/v1/rooms").with(member())
                        .contentType(MediaType.APPLICATION_JSON).content(body("A")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(createRoom);
    }

    @Test
    @DisplayName("404: the site does not exist")
    void siteNotFound() throws Exception {
        when(createRoom.execute(any())).thenThrow(MonitoringError.SITE_NOT_FOUND.with(siteId));

        mockMvc.perform(post("/api/v1/rooms").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content(body("A")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MONITORING_SITE_NOT_FOUND"));
    }

    @Test
    @DisplayName("409: the name already exists in the site")
    void duplicatedName() throws Exception {
        when(createRoom.execute(any())).thenThrow(MonitoringError.ROOM_NAME_DUPLICATED.with(siteId, "A"));

        mockMvc.perform(post("/api/v1/rooms").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content(body("A")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MONITORING_ROOM_NAME_DUPLICATED"));
    }

    @Test
    @DisplayName("200: PATCH keeps accepting the original body with only room_type_id")
    void patchWithOnlyRoomType() throws Exception {
        UUID typeId = UUID.randomUUID();
        when(classifyRoom.execute(any())).thenReturn(snapshot(null));

        mockMvc.perform(patch("/api/v1/rooms/" + roomId).with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"room_type_id\":\"" + typeId + "\"}"))
                .andExpect(status().isOk());

        ArgumentCaptor<ClassifyRoomCommand> command = ArgumentCaptor.forClass(ClassifyRoomCommand.class);
        verify(classifyRoom).execute(command.capture());
        assertEquals(typeId, command.getValue().roomTypeId());
        assertNull(command.getValue().capacity());
    }

    @Test
    @DisplayName("200: PATCH accepts only capacity")
    void patchWithOnlyCapacity() throws Exception {
        when(classifyRoom.execute(any())).thenReturn(snapshot(6));

        mockMvc.perform(patch("/api/v1/rooms/" + roomId).with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"capacity\":6}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.capacity").value(6));

        ArgumentCaptor<ClassifyRoomCommand> command = ArgumentCaptor.forClass(ClassifyRoomCommand.class);
        verify(classifyRoom).execute(command.capture());
        assertNull(command.getValue().roomTypeId());
        assertEquals(6, command.getValue().capacity());
    }

    @Test
    @DisplayName("400: PATCH with capacity 0")
    void patchCapacityZero() throws Exception {
        mockMvc.perform(patch("/api/v1/rooms/" + roomId).with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"capacity\":0}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(classifyRoom);
    }

    @Test
    @DisplayName("400: PATCH with neither field")
    void patchEmpty() throws Exception {
        when(classifyRoom.execute(any())).thenThrow(MonitoringError.ROOM_UPDATE_EMPTY.with());

        mockMvc.perform(patch("/api/v1/rooms/" + roomId).with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MONITORING_ROOM_UPDATE_EMPTY"));
    }

    @Test
    @DisplayName("DELETE 204: an administrator deletes a room; a MEMBER gets 403")
    void deleteRoom() throws Exception {
        UUID roomId = UUID.randomUUID();
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/v1/rooms/" + roomId).with(admin()))
                .andExpect(status().isNoContent());
        verify(deleteRoom).execute(roomId);

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/v1/rooms/" + UUID.randomUUID()).with(member()))
                .andExpect(status().isForbidden());
    }
}
