package com.pe.cloudapi.monitoring.interfaces.rest;

import com.pe.cloudapi.monitoring.application.internal.ports.in.AssignDeviceRoomUseCase;
import com.pe.cloudapi.monitoring.application.internal.ports.in.ListDevicesUseCase;
import com.pe.cloudapi.monitoring.application.internal.ports.in.RegisterDeviceUseCase;
import com.pe.cloudapi.monitoring.application.internal.results.DeviceStatus;
import com.pe.cloudapi.monitoring.domain.model.commands.AssignDeviceRoomCommand;
import com.pe.cloudapi.monitoring.domain.model.entities.Device;
import com.pe.cloudapi.monitoring.domain.model.errors.MonitoringError;
import com.pe.cloudapi.monitoring.domain.model.queries.ListDevicesQuery;
import com.pe.cloudapi.monitoring.interfaces.rest.transform.DeviceResourceAssembler;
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

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = DevicesController.class)
@ContextConfiguration(classes = WebLayerTestConfiguration.class)
@Import({DevicesController.class, DeviceResourceAssembler.class})
@DisplayName("US13/TS8/TS24 - /api/v1/devices administration")
class DevicesAdministrationControllerTest extends WebLayerTestSupport {

    @MockitoBean private ListDevicesUseCase listDevices;
    @MockitoBean private RegisterDeviceUseCase registerDevice;
    @MockitoBean private AssignDeviceRoomUseCase assignDeviceRoom;

    private final UUID roomId = UUID.randomUUID();
    private final UUID deviceId = UUID.randomUUID();

    private DeviceStatus deviceIn(UUID room) {
        return new DeviceStatus(Device.builder().id(deviceId).code("esp32-sala-01").roomId(room).build(), true);
    }

    @Test
    @DisplayName("201: pre-registers a device in a room")
    void createsDevice() throws Exception {
        when(registerDevice.execute(any())).thenReturn(deviceIn(roomId));

        mockMvc.perform(post("/api/v1/devices").with(admin()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"esp32-sala-01\",\"room_id\":\"" + roomId + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("esp32-sala-01"))
                .andExpect(jsonPath("$.room_id").value(roomId.toString()));
    }

    @Test
    @DisplayName("400: code is required")
    void codeIsRequired() throws Exception {
        mockMvc.perform(post("/api/v1/devices").with(admin()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"room_id\":\"" + roomId + "\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(registerDevice);
    }

    @Test
    @DisplayName("401: no token")
    void anonymousIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/devices").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"x\",\"room_id\":\"" + roomId + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("404: the room does not exist")
    void roomNotFound() throws Exception {
        when(registerDevice.execute(any())).thenThrow(MonitoringError.ROOM_NOT_FOUND.with(roomId));

        mockMvc.perform(post("/api/v1/devices").with(admin()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"x\",\"room_id\":\"" + roomId + "\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MONITORING_ROOM_NOT_FOUND"));
    }

    @Test
    @DisplayName("409: the device code already exists")
    void duplicatedCode() throws Exception {
        when(registerDevice.execute(any())).thenThrow(MonitoringError.DEVICE_CODE_DUPLICATED.with("x"));

        mockMvc.perform(post("/api/v1/devices").with(admin()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"x\",\"room_id\":\"" + roomId + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MONITORING_DEVICE_CODE_DUPLICATED"));
    }

    @Test
    @DisplayName("409: a device in another room needs confirmation, and the body names the current room")
    void alreadyLinked() throws Exception {
        UUID current = UUID.randomUUID();
        when(assignDeviceRoom.execute(any())).thenThrow(
                MonitoringError.DEVICE_ALREADY_LINKED.with("esp32-sala-01", "sala-01")
                        .withContext(Map.of("current_room_id", current, "current_room_code", "sala-01")));

        mockMvc.perform(patch("/api/v1/devices/" + deviceId).with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"room_id\":\"" + roomId + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MONITORING_DEVICE_ALREADY_LINKED"))
                .andExpect(jsonPath("$.details.current_room_id").value(current.toString()))
                .andExpect(jsonPath("$.details.current_room_code").value("sala-01"));
    }

    @Test
    @DisplayName("200: with confirm_reassign the device is moved")
    void reassignConfirmed() throws Exception {
        when(assignDeviceRoom.execute(any())).thenReturn(deviceIn(roomId));

        mockMvc.perform(patch("/api/v1/devices/" + deviceId).with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"room_id\":\"" + roomId + "\",\"confirm_reassign\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.room_id").value(roomId.toString()));

        ArgumentCaptor<AssignDeviceRoomCommand> command = ArgumentCaptor.forClass(AssignDeviceRoomCommand.class);
        verify(assignDeviceRoom).execute(command.capture());
        assertTrue(command.getValue().confirmReassign());
    }

    @Test
    @DisplayName("404: PATCH on an unknown device")
    void patchUnknownDevice() throws Exception {
        when(assignDeviceRoom.execute(any())).thenThrow(MonitoringError.DEVICE_NOT_FOUND.with(deviceId));

        mockMvc.perform(patch("/api/v1/devices/" + deviceId).with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"room_id\":\"" + roomId + "\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("403: a MEMBER cannot move devices")
    void memberForbidden() throws Exception {
        mockMvc.perform(patch("/api/v1/devices/" + deviceId).with(member())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"room_id\":\"" + roomId + "\"}"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(assignDeviceRoom);
    }

    @Test
    @DisplayName("200: GET filters by siteId")
    void listsBySite() throws Exception {
        UUID siteId = UUID.randomUUID();
        when(listDevices.execute(any())).thenReturn(List.of(deviceIn(roomId)));

        mockMvc.perform(get("/api/v1/devices").param("siteId", siteId.toString()).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("esp32-sala-01"));

        ArgumentCaptor<ListDevicesQuery> query = ArgumentCaptor.forClass(ListDevicesQuery.class);
        verify(listDevices).execute(query.capture());
        assertEquals(siteId, query.getValue().siteId());
    }

    @Test
    @DisplayName("404: GET with an unknown siteId")
    void listsByUnknownSite() throws Exception {
        UUID siteId = UUID.randomUUID();
        when(listDevices.execute(any())).thenThrow(MonitoringError.SITE_NOT_FOUND.with(siteId));

        mockMvc.perform(get("/api/v1/devices").param("siteId", siteId.toString()).with(admin()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MONITORING_SITE_NOT_FOUND"));
    }
}
