package com.pe.cloudapi.monitoring.application.internal.usecases;

import com.pe.cloudapi.alerting.application.internal.results.RoomThresholds;
import com.pe.cloudapi.alerting.application.internal.usecases.ResolveRoomThresholdsUseCaseImpl;
import com.pe.cloudapi.alerting.domain.model.valueobjects.RoomProfile;
import com.pe.cloudapi.alerting.domain.ports.out.RoomProfileProvider;
import com.pe.cloudapi.alerting.domain.ports.out.ThresholdRepository;
import com.pe.cloudapi.monitoring.domain.model.aggregates.Room;
import com.pe.cloudapi.monitoring.domain.model.aggregates.RoomType;
import com.pe.cloudapi.monitoring.domain.model.aggregates.Site;
import com.pe.cloudapi.monitoring.domain.model.commands.AssignDeviceRoomCommand;
import com.pe.cloudapi.monitoring.domain.model.commands.ClassifyRoomCommand;
import com.pe.cloudapi.monitoring.domain.model.commands.RegisterDeviceCommand;
import com.pe.cloudapi.monitoring.domain.model.commands.RegisterRoomCommand;
import com.pe.cloudapi.monitoring.domain.model.entities.Device;
import com.pe.cloudapi.monitoring.domain.model.queries.ListDevicesQuery;
import com.pe.cloudapi.monitoring.domain.ports.out.DeviceRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.RoomReadingRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.RoomRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.RoomTypeRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.SiteRepository;
import com.pe.cloudapi.shared.domain.model.errors.DomainException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("US11/US13/TS24 - room and device administration use cases")
class RoomAndDeviceAdministrationUseCasesTest {

    final SiteRepository sites = mock(SiteRepository.class);
    final RoomRepository rooms = mock(RoomRepository.class);
    final RoomTypeRepository roomTypes = mock(RoomTypeRepository.class);
    final RoomReadingRepository readings = mock(RoomReadingRepository.class);
    final DeviceRepository devices = mock(DeviceRepository.class);
    final UUID siteId = UUID.randomUUID();
    final UUID roomId = UUID.randomUUID();

    final CreateRoomUseCaseImpl createRoom = new CreateRoomUseCaseImpl(sites, rooms, roomTypes);
    final ClassifyRoomUseCaseImpl classifyRoom = new ClassifyRoomUseCaseImpl(rooms, roomTypes, readings);
    final RegisterDeviceUseCaseImpl registerDevice = new RegisterDeviceUseCaseImpl(devices, rooms);
    final AssignDeviceRoomUseCaseImpl assignDevice = new AssignDeviceRoomUseCaseImpl(devices, rooms);
    final ListDevicesUseCaseImpl listDevices = new ListDevicesUseCaseImpl(devices, sites, rooms);
    final DeleteRoomUseCaseImpl deleteRoom = new DeleteRoomUseCaseImpl(rooms, devices);

    void givenSite() {
        when(sites.findById(siteId)).thenReturn(Optional.of(Site.builder().id(siteId).build()));
        when(rooms.save(any())).thenAnswer(call -> {
            Room r = call.getArgument(0);
            return r.toBuilder().id(roomId).build();
        });
    }

    @Test
    @DisplayName("creates an unclassified room with the code derived from the name")
    void createsRoomWithDerivedCode() {
        givenSite();
        var snapshot = createRoom.execute(new RegisterRoomCommand(siteId, "  Sala Reuniones Ñandú 1 ", null, null, 6));

        ArgumentCaptor<Room> saved = ArgumentCaptor.forClass(Room.class);
        verify(rooms).save(saved.capture());
        assertEquals("sala-reuniones-nandu-1", saved.getValue().getCode());
        assertEquals("Sala Reuniones Ñandú 1", saved.getValue().getDisplayName());
        assertEquals(6, saved.getValue().getCapacity());
        assertFalse(snapshot.room().isClassified());
        assertTrue(saved.getValue().isActive());
        verify(sites).lockById(siteId);
    }

    @Test
    @DisplayName("404: the site does not exist")
    void unknownSite() {
        when(sites.findById(siteId)).thenReturn(Optional.empty());
        var ex = assertThrows(DomainException.class,
                () -> createRoom.execute(new RegisterRoomCommand(siteId, "A", null, null, null)));
        assertEquals("MONITORING_SITE_NOT_FOUND", ex.getCode());
        verify(rooms, never()).save(any());
    }

    @Test
    @DisplayName("409: the name is duplicated ignoring case")
    void duplicatedNameIgnoringCase() {
        givenSite();
        when(rooms.findAllBySiteId(siteId)).thenReturn(List.of(
                Room.builder().id(UUID.randomUUID()).siteId(siteId).code("x").displayName("Cabina 1").build()));
        var ex = assertThrows(DomainException.class,
                () -> createRoom.execute(new RegisterRoomCommand(siteId, "cabina 1", null, null, null)));
        assertEquals("MONITORING_ROOM_NAME_DUPLICATED", ex.getCode());
        verify(rooms, never()).save(any());
    }

    @Test
    @DisplayName("409: an explicit code already used in the site")
    void duplicatedCode() {
        givenSite();
        when(rooms.findBySiteIdAndCode(siteId, "sala-01")).thenReturn(Optional.of(Room.builder().build()));
        var ex = assertThrows(DomainException.class,
                () -> createRoom.execute(new RegisterRoomCommand(siteId, "Otra", "sala-01", null, null)));
        assertEquals("MONITORING_ROOM_CODE_ALREADY_USED", ex.getCode());
    }

    @Test
    @DisplayName("400: no code can be derived from a name without letters or digits")
    void nameWithoutSlug() {
        givenSite();
        var ex = assertThrows(DomainException.class,
                () -> createRoom.execute(new RegisterRoomCommand(siteId, "***", null, null, null)));
        assertEquals("MONITORING_ROOM_CODE_INVALID", ex.getCode());
    }

    @Test
    @DisplayName("a room created without type gets no thresholds, the same as an auto-registered one")
    void unclassifiedRoomResolvesLikeAnAutoRegisteredOne() {
        givenSite();
        createRoom.execute(new RegisterRoomCommand(siteId, "Cabina 2", null, null, null));
        ArgumentCaptor<Room> saved = ArgumentCaptor.forClass(Room.class);
        verify(rooms).save(saved.capture());
        Room manual = saved.getValue();
        Room auto = new Room(com.pe.cloudapi.monitoring.domain.model.commands.CreateRoomCommand
                .autoRegistered(siteId, "sala-auto"));

        RoomProfileProvider provider = mock(RoomProfileProvider.class);
        when(provider.rooms()).thenReturn(List.of(
                new RoomProfile(manual.getCode(), manual.getRoomTypeId()),
                new RoomProfile(auto.getCode(), auto.getRoomTypeId())));
        List<RoomThresholds> resolved = new ResolveRoomThresholdsUseCaseImpl(
                provider, mock(ThresholdRepository.class)).execute();

        assertEquals(2, resolved.size());
        assertEquals(auto.isClassified(), manual.isClassified());
        assertEquals(resolved.get(1).thresholds(), resolved.get(0).thresholds());
        assertTrue(resolved.get(0).thresholds().isEmpty());
    }

    @Test
    @DisplayName("classifies at creation when a room type of the same site comes")
    void createsRoomWithType() {
        givenSite();
        UUID typeId = UUID.randomUUID();
        when(roomTypes.findById(typeId)).thenReturn(Optional.of(RoomType.builder().id(typeId).siteId(siteId).build()));
        var snapshot = createRoom.execute(new RegisterRoomCommand(siteId, "Cabina 3", null, typeId, null));
        assertTrue(snapshot.room().isClassified());
        assertTrue(snapshot.roomType().isPresent());
    }

    @Test
    @DisplayName("PATCH with only capacity keeps the room type")
    void capacityOnlyKeepsType() {
        UUID typeId = UUID.randomUUID();
        Room room = Room.builder().id(roomId).siteId(siteId).roomTypeId(typeId).capacity(1).build();
        when(rooms.findById(roomId)).thenReturn(Optional.of(room));
        when(rooms.save(any())).thenAnswer(call -> call.getArgument(0));
        when(roomTypes.findById(typeId)).thenReturn(Optional.of(RoomType.builder().id(typeId).siteId(siteId).build()));
        when(readings.findLatest(roomId)).thenReturn(Optional.empty());

        var snapshot = classifyRoom.execute(new ClassifyRoomCommand(roomId, null, 8));

        assertEquals(8, snapshot.room().getCapacity());
        assertEquals(typeId, snapshot.room().getRoomTypeId());
    }

    @Test
    @DisplayName("PATCH with only the room type (original body) leaves capacity alone")
    void typeOnlyKeepsCapacity() {
        UUID typeId = UUID.randomUUID();
        Room room = Room.builder().id(roomId).siteId(siteId).capacity(4).build();
        when(rooms.findById(roomId)).thenReturn(Optional.of(room));
        when(rooms.save(any())).thenAnswer(call -> call.getArgument(0));
        when(roomTypes.findById(typeId)).thenReturn(Optional.of(RoomType.builder().id(typeId).siteId(siteId).build()));
        when(readings.findLatest(roomId)).thenReturn(Optional.empty());

        var snapshot = classifyRoom.execute(new ClassifyRoomCommand(roomId, typeId));

        assertEquals(typeId, snapshot.room().getRoomTypeId());
        assertEquals(4, snapshot.room().getCapacity());
    }

    @Test
    @DisplayName("400: PATCH with neither field or capacity out of range")
    void rejectsEmptyAndOutOfRange() {
        assertEquals("MONITORING_ROOM_UPDATE_EMPTY", assertThrows(DomainException.class,
                () -> classifyRoom.execute(new ClassifyRoomCommand(roomId, null, null))).getCode());
        assertEquals("MONITORING_ROOM_CAPACITY_OUT_OF_RANGE", assertThrows(DomainException.class,
                () -> classifyRoom.execute(new ClassifyRoomCommand(roomId, null, 501))).getCode());
    }

    @Test
    @DisplayName("device pre-registration: 201 path, unknown room and duplicated code")
    void registersDevice() {
        when(rooms.findById(roomId)).thenReturn(Optional.of(Room.builder().id(roomId).build()));
        when(devices.save(any())).thenAnswer(call -> call.getArgument(0));

        var status = registerDevice.execute(new RegisterDeviceCommand(" esp32-a ", roomId));
        assertEquals("esp32-a", status.device().getCode());
        assertEquals(roomId, status.device().getRoomId());

        when(devices.findByCode("esp32-b")).thenReturn(Optional.of(Device.builder().build()));
        assertEquals("MONITORING_DEVICE_CODE_DUPLICATED", assertThrows(DomainException.class,
                () -> registerDevice.execute(new RegisterDeviceCommand("esp32-b", roomId))).getCode());

        when(rooms.findById(roomId)).thenReturn(Optional.empty());
        assertEquals("MONITORING_ROOM_NOT_FOUND", assertThrows(DomainException.class,
                () -> registerDevice.execute(new RegisterDeviceCommand("esp32-c", roomId))).getCode());
    }

    @Test
    @DisplayName("reassigning a linked device without confirmation fails with the current room")
    void reassignNeedsConfirmation() {
        UUID deviceId = UUID.randomUUID();
        UUID current = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        when(devices.findById(deviceId)).thenReturn(Optional.of(
                Device.builder().id(deviceId).code("esp32-a").roomId(current).build()));
        when(rooms.findById(target)).thenReturn(Optional.of(Room.builder().id(target).code("sala-02").build()));
        when(rooms.findById(current)).thenReturn(Optional.of(Room.builder().id(current).code("sala-01").build()));

        var ex = assertThrows(DomainException.class,
                () -> assignDevice.execute(new AssignDeviceRoomCommand(deviceId, target, false)));

        assertEquals("MONITORING_DEVICE_ALREADY_LINKED", ex.getCode());
        Map<String, Object> context = ex.getContext();
        assertEquals(current, context.get("current_room_id"));
        assertEquals("sala-01", context.get("current_room_code"));
        verify(devices, never()).save(any());
    }

    @Test
    @DisplayName("reassigning with confirmation moves the device")
    void reassignConfirmed() {
        UUID deviceId = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        when(devices.findById(deviceId)).thenReturn(Optional.of(
                Device.builder().id(deviceId).code("esp32-a").roomId(UUID.randomUUID()).build()));
        when(rooms.findById(target)).thenReturn(Optional.of(Room.builder().id(target).build()));
        when(devices.save(any())).thenAnswer(call -> call.getArgument(0));

        var status = assignDevice.execute(new AssignDeviceRoomCommand(deviceId, target, true));

        assertEquals(target, status.device().getRoomId());
    }

    @Test
    @DisplayName("assigning to the same room needs no confirmation; unknown device is 404")
    void sameRoomAndUnknownDevice() {
        UUID deviceId = UUID.randomUUID();
        when(devices.findById(deviceId)).thenReturn(Optional.of(
                Device.builder().id(deviceId).code("esp32-a").roomId(roomId).build()));
        when(rooms.findById(roomId)).thenReturn(Optional.of(Room.builder().id(roomId).build()));
        when(devices.save(any())).thenAnswer(call -> call.getArgument(0));
        assertEquals(roomId, assignDevice.execute(new AssignDeviceRoomCommand(deviceId, roomId, false))
                .device().getRoomId());

        UUID unknown = UUID.randomUUID();
        when(devices.findById(unknown)).thenReturn(Optional.empty());
        assertEquals("MONITORING_DEVICE_NOT_FOUND", assertThrows(DomainException.class,
                () -> assignDevice.execute(new AssignDeviceRoomCommand(unknown, roomId, false))).getCode());
    }

    @Test
    @DisplayName("TS24: listing by site keeps only devices of that site; unknown site is 404")
    void listsBySite() {
        UUID inSite = UUID.randomUUID();
        when(sites.findById(siteId)).thenReturn(Optional.of(Site.builder().id(siteId).build()));
        when(rooms.findAllBySiteId(siteId)).thenReturn(List.of(Room.builder().id(inSite).build()));
        when(devices.findAll()).thenReturn(List.of(
                Device.builder().code("in").roomId(inSite).build(),
                Device.builder().code("out").roomId(UUID.randomUUID()).build()));

        var result = listDevices.execute(new ListDevicesQuery(null, siteId));
        assertEquals(1, result.size());
        assertEquals("in", result.getFirst().device().getCode());

        UUID unknown = UUID.randomUUID();
        when(sites.findById(unknown)).thenReturn(Optional.empty());
        assertEquals("MONITORING_SITE_NOT_FOUND", assertThrows(DomainException.class,
                () -> listDevices.execute(new ListDevicesQuery(null, unknown))).getCode());
    }

    @Test
    @DisplayName("deleting a room soft-deletes it together with its devices")
    void deleteRoomUnassignsDevices() {
        UUID roomId = UUID.randomUUID();
        com.pe.cloudapi.monitoring.domain.model.entities.Device device =
                com.pe.cloudapi.monitoring.domain.model.entities.Device.builder()
                        .id(UUID.randomUUID()).code("esp32-sala-01").roomId(roomId).build();
        when(rooms.findById(roomId)).thenReturn(java.util.Optional.of(
                com.pe.cloudapi.monitoring.domain.model.aggregates.Room.builder().id(roomId).code("sala-01").build()));
        when(devices.findAllByRoomId(roomId)).thenReturn(java.util.List.of(device));

        deleteRoom.execute(roomId);

        verify(devices).delete(device.getId());
        verify(rooms).delete(roomId);
    }

    @Test
    @DisplayName("deleting a room that does not exist answers MONITORING_ROOM_NOT_FOUND")
    void deleteUnknownRoom() {
        UUID roomId = UUID.randomUUID();
        when(rooms.findById(roomId)).thenReturn(java.util.Optional.empty());
        assertThrows(com.pe.cloudapi.shared.domain.model.errors.DomainException.class, () -> deleteRoom.execute(roomId));
        verify(rooms, never()).delete(any());
    }
}
