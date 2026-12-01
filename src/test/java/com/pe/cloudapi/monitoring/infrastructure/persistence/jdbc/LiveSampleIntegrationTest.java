package com.pe.cloudapi.monitoring.infrastructure.persistence.jdbc;

import com.pe.cloudapi.monitoring.domain.model.aggregates.Room;
import com.pe.cloudapi.monitoring.domain.model.aggregates.Site;
import com.pe.cloudapi.monitoring.domain.model.commands.CreateRoomCommand;
import com.pe.cloudapi.monitoring.domain.model.commands.CreateSiteCommand;
import com.pe.cloudapi.monitoring.domain.model.valueobjects.LiveSample;
import com.pe.cloudapi.monitoring.domain.ports.out.LiveSampleRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.RoomRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.SiteRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
@DisplayName("Live samples on PostgreSQL: one row per room, the newest wins")
class LiveSampleIntegrationTest {

    @Autowired LiveSampleRepository liveSamples;
    @Autowired SiteRepository sites;
    @Autowired RoomRepository rooms;
    @PersistenceContext EntityManager entityManager;

    @Test
    @DisplayName("keeps the newest sample and ignores an older one that arrives late")
    void newestWins() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Site site = sites.save(new Site(new CreateSiteCommand("live-" + suffix, "Live test", "Lab", "America/Lima")));
        Room room = rooms.save(new Room(new CreateRoomCommand(site.getId(), "sala-01", "sala-01")));
        entityManager.flush();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS);

        assertThat(liveSamples.findByRoomId(room.getId())).isEmpty();
        liveSamples.saveIfNewer(new LiveSample(room.getId(), now, null, 41.5f, 24.2f, 58f, true, 120f));
        liveSamples.saveIfNewer(new LiveSample(room.getId(), now.minusSeconds(10), null, 90f, 30f, 90f, false, 5f));

        LiveSample stored = liveSamples.findByRoomId(room.getId()).orElseThrow();
        assertThat(stored.sampledAt().toInstant()).isEqualTo(now.toInstant());
        assertThat(stored.tempC()).isEqualTo(24.2f);
        assertThat(stored.movement()).isTrue();
        assertThat(stored.receivedAt()).isNotNull();

        liveSamples.saveIfNewer(new LiveSample(room.getId(), now.plusSeconds(5), null, null, 24.4f, 58.5f, false, null));
        LiveSample newer = liveSamples.findByRoomId(room.getId()).orElseThrow();
        assertThat(newer.tempC()).isEqualTo(24.4f);
        assertThat(newer.laeq()).isNull();
    }
}
