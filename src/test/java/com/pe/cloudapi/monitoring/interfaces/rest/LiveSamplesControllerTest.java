package com.pe.cloudapi.monitoring.interfaces.rest;

import com.pe.cloudapi.monitoring.domain.model.aggregates.Room;
import com.pe.cloudapi.monitoring.domain.model.aggregates.Site;
import com.pe.cloudapi.monitoring.domain.model.valueobjects.LiveSample;
import com.pe.cloudapi.monitoring.domain.ports.out.LiveSampleRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.RoomRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.SiteRepository;
import com.pe.cloudapi.support.WebLayerTestConfiguration;
import com.pe.cloudapi.support.WebLayerTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = LiveSamplesController.class)
@ContextConfiguration(classes = WebLayerTestConfiguration.class)
@Import(LiveSamplesController.class)
@DisplayName("Live samples: the Edge stores the latest per room, the page reads it")
class LiveSamplesControllerTest extends WebLayerTestSupport {

    @MockitoBean private RoomRepository rooms;
    @MockitoBean private LiveSampleRepository liveSamples;
    @Autowired private SiteRepository sites;

    private static final String BATCH = """
            {"site_code":"coworking-lima-centro","samples":[
              {"room_code":"sala-01","ts":"2026-12-01T21:50:03Z","laeq":30,"temp_c":31.2,"rh_pct":67.1,"movement":true,"distance_cm":155.9},
              {"room_code":"sala-nueva","ts":"2026-12-01T21:50:03Z","temp_c":22}]}""";

    @Test
    @DisplayName("202: stores known rooms and skips the ones the cloud does not know yet")
    void edgeStoresSamples() throws Exception {
        Site site = Site.builder().id(UUID.randomUUID()).code("coworking-lima-centro").name("Lima").build();
        Room room = Room.builder().id(UUID.randomUUID()).siteId(site.getId()).code("sala-01").displayName("sala-01").active(true).build();
        Mockito.reset(sites);
        when(sites.findByCode("coworking-lima-centro")).thenReturn(Optional.of(site));
        when(rooms.findBySiteIdAndCode(site.getId(), "sala-01")).thenReturn(Optional.of(room));
        when(rooms.findBySiteIdAndCode(site.getId(), "sala-nueva")).thenReturn(Optional.empty());

        mockMvc.perform(post("/api/v1/live-samples").with(edge())
                        .contentType(MediaType.APPLICATION_JSON).content(BATCH))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.stored").value(1))
                .andExpect(jsonPath("$.skipped").value(1));
        ArgumentCaptor<LiveSample> saved = ArgumentCaptor.forClass(LiveSample.class);
        verify(liveSamples).saveIfNewer(saved.capture());
        assertThat(saved.getValue().roomId()).isEqualTo(room.getId());
        assertThat(saved.getValue().rhPct()).isEqualTo(67.1f);
    }

    @Test
    @DisplayName("403: a member cannot send live samples")
    void memberCannotSend() throws Exception {
        mockMvc.perform(post("/api/v1/live-samples").with(member())
                        .contentType(MediaType.APPLICATION_JSON).content(BATCH))
                .andExpect(status().isForbidden());
        verify(liveSamples, never()).saveIfNewer(any());
    }

    @Test
    @DisplayName("200 with the sample and its age; 204 when the room has none")
    void pageReadsLatest() throws Exception {
        Room room = Room.builder().id(UUID.randomUUID()).siteId(UUID.randomUUID()).code("sala-01").displayName("sala-01").active(true).build();
        when(rooms.findById(room.getId())).thenReturn(Optional.of(room));
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        when(liveSamples.findByRoomId(room.getId())).thenReturn(Optional.of(
                new LiveSample(room.getId(), now.minusSeconds(4), now.minusSeconds(3), 30f, 31.2f, 67.1f, true, 155.9f)));

        mockMvc.perform(get("/api/v1/rooms/{id}/live", room.getId()).with(member()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.temp_c").value(31.2))
                .andExpect(jsonPath("$.age_seconds").value(3));

        when(liveSamples.findByRoomId(room.getId())).thenReturn(Optional.empty());
        mockMvc.perform(get("/api/v1/rooms/{id}/live", room.getId()).with(admin()))
                .andExpect(status().isNoContent());
    }

    private static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor edge() {
        return jwt().authorities(new SimpleGrantedAuthority("SCOPE_readings:write"));
    }
}
