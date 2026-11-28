package com.pe.cloudapi.monitoring.application.internal.usecases;

import com.pe.cloudapi.monitoring.domain.model.aggregates.Room;
import com.pe.cloudapi.monitoring.domain.model.aggregates.RoomReading;
import com.pe.cloudapi.monitoring.domain.model.aggregates.Site;
import com.pe.cloudapi.monitoring.domain.model.commands.IngestReadingsCommand;
import com.pe.cloudapi.monitoring.domain.model.entities.Device;
import com.pe.cloudapi.monitoring.domain.model.valueobjects.Climate;
import com.pe.cloudapi.monitoring.domain.ports.out.*;
import com.pe.cloudapi.shared.domain.model.errors.DomainException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class IngestReadingsUseCaseImplTest {
    final SiteRepository sites = mock(SiteRepository.class);
    final RoomRepository rooms = mock(RoomRepository.class);
    final DeviceRepository devices = mock(DeviceRepository.class);
    final RoomReadingRepository readings = mock(RoomReadingRepository.class);
    final IngestReadingsUseCaseImpl useCase =
            new IngestReadingsUseCaseImpl(sites, rooms, devices, readings);
    final UUID siteId = UUID.randomUUID(), roomId = UUID.randomUUID();
    final OffsetDateTime ts = OffsetDateTime.parse("2026-01-01T12:00:00Z");

    IngestReadingsCommand command(String site) {
        var reading = new IngestReadingsCommand.Reading("sala-01", ts, 60, null,
                null, new Climate(25f, 50f), null, null, null);
        return new IngestReadingsCommand(site, List.of(reading));
    }

    void givenSiteAndRoom() {
        when(sites.findByCode("site-2")).thenReturn(Optional.of(
                Site.builder().id(siteId).code("site-2").build()));
        when(rooms.findBySiteIdAndCode(siteId, "sala-01")).thenReturn(Optional.of(
                Room.builder().id(roomId).build()));
    }

    @Test
    void usesTheExplicitSiteRatherThanTheOldest() {
        givenSiteAndRoom();
        when(readings.findByRoomIdAndTs(roomId, ts)).thenReturn(Optional.empty());
        var result = useCase.execute(command("site-2"));
        assertEquals(1, result.inserted());
        verify(sites).lockById(siteId);
        verify(sites, never()).findDefault();
        verify(rooms).findBySiteIdAndCode(siteId, "sala-01");
    }

    @Test
    void rejectsAmbiguousLegacyBatch() {
        when(sites.findAll()).thenReturn(List.of(
                Site.builder().id(siteId).build(), Site.builder().id(UUID.randomUUID()).build()));
        assertThrows(DomainException.class, () -> useCase.execute(command(null)));
        verifyNoInteractions(rooms, devices, readings);
    }

    @Test
    void acceptsLegacyBatchForASingleSite() {
        givenSiteAndRoom();
        when(sites.findAll()).thenReturn(List.of(Site.builder().id(siteId).build()));
        assertEquals(1, useCase.execute(command(null)).inserted());
    }

    @Test
    void rejectsUnknownSiteWithoutCreatingRooms() {
        when(sites.findByCode("site-2")).thenReturn(Optional.empty());
        assertThrows(DomainException.class, () -> useCase.execute(command("site-2")));
        verifyNoInteractions(rooms, readings);
    }

    @Test
    void replacesMetricsOfRecalculatedMinuteUsingTheExistingIdentity() {
        givenSiteAndRoom();
        UUID readingId = UUID.randomUUID();
        when(readings.findByRoomIdAndTs(roomId, ts)).thenReturn(Optional.of(
                RoomReading.builder().id(readingId).build()));
        var result = useCase.execute(command("site-2"));
        assertEquals(0, result.inserted());
        assertEquals(1, result.updated());
        var saved = ArgumentCaptor.forClass(RoomReading.class);
        verify(readings).save(saved.capture());
        assertEquals(readingId, saved.getValue().getId());
        assertEquals(25f, saved.getValue().getClimate().tempC());
    }

    IngestReadingsCommand commandFromDevice(String deviceCode) {
        var device = new IngestReadingsCommand.Reading.Device(deviceCode, "0.1.0", ts, 5L, 0L);
        var reading = new IngestReadingsCommand.Reading("sala-01", ts, 60, device,
                null, new Climate(25f, 50f), null, null, null);
        return new IngestReadingsCommand("site-2", List.of(reading));
    }

    @Test
    void storesTheReadingInTheRoomAssignedToAnExistingDevice() {
        givenSiteAndRoom();
        UUID assignedRoom = UUID.randomUUID();
        Device existing = Device.builder().id(UUID.randomUUID()).code("esp32-a").roomId(assignedRoom).build();
        when(devices.findByCode("esp32-a")).thenReturn(Optional.of(existing));
        when(readings.findByRoomIdAndTs(assignedRoom, ts)).thenReturn(Optional.empty());

        useCase.execute(commandFromDevice("esp32-a"));

        var saved = ArgumentCaptor.forClass(RoomReading.class);
        verify(readings).save(saved.capture());
        assertEquals(assignedRoom, saved.getValue().getRoomId());
        verify(rooms, never()).findBySiteIdAndCode(any(), any());
        var savedDevice = ArgumentCaptor.forClass(Device.class);
        verify(devices).save(savedDevice.capture());
        assertEquals(assignedRoom, savedDevice.getValue().getRoomId());
    }

    @Test
    void aBrandNewDeviceBehavesAsBefore() {
        givenSiteAndRoom();
        when(devices.findByCode("esp32-new")).thenReturn(Optional.empty());
        when(readings.findByRoomIdAndTs(roomId, ts)).thenReturn(Optional.empty());

        useCase.execute(commandFromDevice("esp32-new"));

        var saved = ArgumentCaptor.forClass(RoomReading.class);
        verify(readings).save(saved.capture());
        assertEquals(roomId, saved.getValue().getRoomId());
        var savedDevice = ArgumentCaptor.forClass(Device.class);
        verify(devices).save(savedDevice.capture());
        assertEquals(roomId, savedDevice.getValue().getRoomId());
        assertEquals("esp32-new", savedDevice.getValue().getCode());
    }

    @Test
    void aDeviceStillInTheRoomOfItsCodeKeepsWorkingTheSame() {
        givenSiteAndRoom();
        Device existing = Device.builder().id(UUID.randomUUID()).code("esp32-a").roomId(roomId).build();
        when(devices.findByCode("esp32-a")).thenReturn(Optional.of(existing));
        when(readings.findByRoomIdAndTs(roomId, ts)).thenReturn(Optional.empty());

        useCase.execute(commandFromDevice("esp32-a"));

        var saved = ArgumentCaptor.forClass(RoomReading.class);
        verify(readings).save(saved.capture());
        assertEquals(roomId, saved.getValue().getRoomId());
    }
}
