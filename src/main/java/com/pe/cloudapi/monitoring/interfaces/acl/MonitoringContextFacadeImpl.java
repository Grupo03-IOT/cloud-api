package com.pe.cloudapi.monitoring.interfaces.acl;

import com.pe.cloudapi.monitoring.application.internal.ports.in.FindRoomByCodeUseCase;
import com.pe.cloudapi.monitoring.application.internal.ports.in.GetReadingsInRangeUseCase;
import com.pe.cloudapi.monitoring.application.internal.ports.in.GetRoomContextUseCase;
import com.pe.cloudapi.monitoring.application.internal.ports.in.ListRoomsUseCase;
import com.pe.cloudapi.monitoring.application.internal.ports.in.ListSiteRoomsUseCase;
import com.pe.cloudapi.monitoring.application.internal.results.RoomContext;
import com.pe.cloudapi.monitoring.application.internal.results.RoomReadings;
import com.pe.cloudapi.monitoring.application.internal.results.RoomSnapshot;

import java.util.List;
import com.pe.cloudapi.monitoring.domain.model.queries.FindRoomByCodeQuery;
import com.pe.cloudapi.monitoring.domain.model.queries.GetReadingsInRangeQuery;
import com.pe.cloudapi.monitoring.domain.model.queries.GetRoomQuery;
import com.pe.cloudapi.monitoring.domain.model.queries.ListSiteRoomsQuery;
import com.pe.cloudapi.monitoring.application.internal.access.CredentialSite;
import com.pe.cloudapi.monitoring.application.internal.access.SiteAccess;
import com.pe.cloudapi.monitoring.domain.model.aggregates.Site;
import com.pe.cloudapi.monitoring.domain.ports.out.SiteAccessRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.SiteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Delega en los casos de uso de {@code monitoring}, nunca en sus repositorios.
 */
@Service
@RequiredArgsConstructor
public class MonitoringContextFacadeImpl implements MonitoringContextFacade {

    private final GetReadingsInRangeUseCase getReadingsInRange;
    private final ListRoomsUseCase listRooms;
    private final GetRoomContextUseCase getRoomContext;
    private final ListSiteRoomsUseCase listSiteRooms;
    private final FindRoomByCodeUseCase findRoomByCode;
    private final SiteAccess siteAccess;
    private final SiteAccessRepository siteAccessRepository;
    private final SiteRepository sites;

    @Override
    public RoomReadings readingsInRange(UUID roomId, OffsetDateTime from, OffsetDateTime to) {
        return getReadingsInRange.execute(new GetReadingsInRangeQuery(roomId, from, to));
    }

    @Override
    public List<RoomSnapshot> rooms() {
        return listRooms.execute();
    }

    @Override
    public RoomContext room(UUID roomId) {
        return getRoomContext.execute(new GetRoomQuery(roomId));
    }

    @Override
    public List<RoomContext> roomsOfSite(UUID siteId) {
        return listSiteRooms.execute(new ListSiteRoomsQuery(siteId));
    }

    @Override
    public UUID roomIdByCode(String siteCode, String roomCode) {
        return findRoomByCode.execute(new FindRoomByCodeQuery(siteCode, roomCode)).getId();
    }

    @Override
    public Optional<Set<UUID>> visibleRoomIds() {
        return siteAccess.restrictedRoomIds();
    }

    @Override
    public void requireRoom(UUID roomId) {
        siteAccess.requireRoom(roomId);
    }

    @Override
    public void requireSite(UUID siteId) {
        siteAccess.requireSite(siteId);
    }

    @Override
    public void requireRoomType(UUID roomTypeId) {
        siteAccess.requireRoomType(roomTypeId);
    }

    @Override
    public Optional<Set<UUID>> visibleUserIds() {
        return siteAccess.restrictedSiteIds().map(siteAccessRepository::peopleOfSites);
    }

    @Override
    public boolean canManageMember(UUID userId) {
        return siteAccess.restrictedSiteIds()
                .map(siteIds -> siteAccessRepository.membersOfSites(siteIds).contains(userId))
                .orElse(true);
    }

    @Override
    public Optional<Set<String>> visibleSiteCodes() {
        return siteAccess.restrictedSiteIds().map(siteIds -> siteIds.stream()
                .map(sites::findById).flatMap(Optional::stream)
                .map(site -> site.getCode().toLowerCase())
                .collect(Collectors.toSet()));
    }

    @Override
    public boolean canUseSiteCode(String siteCode) {
        return siteCode != null && sites.findByCode(siteCode)
                .map(Site::getId).map(siteAccess::canSeeSite).orElse(false);
    }

    @Override
    public Optional<String> credentialSiteCode() {
        return CredentialSite.boundSiteCode();
    }

    @Override
    public Optional<UUID> credentialSiteId() {
        return CredentialSite.boundSiteCode().flatMap(sites::findByCode).map(Site::getId);
    }

    @Override
    public String effectiveSiteCode(String requested) {
        return CredentialSite.effectiveSiteCode(requested);
    }
}
