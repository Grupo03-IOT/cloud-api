package com.pe.cloudapi.acceptance.steps;

import com.pe.cloudapi.monitoring.domain.model.aggregates.Room;
import com.pe.cloudapi.monitoring.domain.model.aggregates.RoomReading;
import com.pe.cloudapi.monitoring.domain.model.valueobjects.AcousticMetrics;
import com.pe.cloudapi.monitoring.domain.model.valueobjects.Climate;
import com.pe.cloudapi.monitoring.domain.model.valueobjects.DataQuality;
import com.pe.cloudapi.monitoring.domain.model.valueobjects.Occupancy;
import com.pe.cloudapi.monitoring.domain.model.valueobjects.ThermalComfort;
import com.pe.cloudapi.monitoring.domain.ports.out.RoomReadingRepository;
import com.pe.cloudapi.monitoring.domain.ports.out.RoomRepository;
import io.cucumber.java.Before;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.jayway.jsonpath.JsonPath.read;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** Step definitions for TS10 - per-minute readings of a room. */
public class RoomReadingsSteps {

    @Autowired private MockMvc mockMvc;
    @Autowired private RoomRepository roomRepository;
    @Autowired private RoomReadingRepository readingRepository;

    private JwtRequestPostProcessor user;
    private UUID roomId;
    private MvcResult result;

    @Before
    public void resetRepositories() {
        reset(roomRepository, readingRepository);
    }

    @Given("un cliente autenticado como {string}")
    public void unClienteAutenticadoComo(String role) {
        user = jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Given("una sala existente con lecturas a las {string}, {string}, {string} y {string}")
    public void unaSalaExistenteConLecturas(String a, String b, String c, String d) {
        roomId = UUID.randomUUID();
        when(roomRepository.findById(roomId)).thenReturn(Optional.of(
                Room.builder().id(roomId).siteId(UUID.randomUUID()).code("sala-01")
                        .displayName("Sala 01").active(true).build()));
        List<RoomReading> stored = List.of(a, b, c, d).stream()
                .map(OffsetDateTime::parse).map(this::readingAt).toList();
        when(readingRepository.findInRange(eq(roomId), any(), any())).thenAnswer(inv -> {
            OffsetDateTime from = inv.getArgument(1);
            OffsetDateTime to = inv.getArgument(2);
            return stored.stream()
                    .filter(r -> !r.getTs().isBefore(from) && !r.getTs().isAfter(to))
                    .toList();
        });
    }

    @Given("una sala que no existe")
    public void unaSalaQueNoExiste() {
        roomId = UUID.randomUUID();
        when(roomRepository.findById(roomId)).thenReturn(Optional.empty());
    }

    @When("consulto las lecturas de la sala desde {string} hasta {string}")
    public void consultoLasLecturas(String from, String to) throws Exception {
        result = mockMvc.perform(get("/api/v1/rooms/{roomId}/readings", roomId)
                        .param("from", from).param("to", to).with(user))
                .andReturn();
    }

    @Then("la respuesta de lecturas tiene estado {int}")
    public void laRespuestaTieneEstado(int status) {
        assertThat(result.getResponse().getStatus()).isEqualTo(status);
    }

    @Then("la serie devuelta contiene solo los minutos {string} y {string}")
    public void laSerieContieneSoloLosMinutos(String first, String second) throws Exception {
        List<String> timestamps = read(result.getResponse().getContentAsString(), "$[*].ts");
        assertThat(timestamps.stream().map(OffsetDateTime::parse).toList())
                .containsExactly(OffsetDateTime.parse(first), OffsetDateTime.parse(second));
    }

    @Then("el código de error de lecturas es {string}")
    public void elCodigoDeErrorEs(String code) throws Exception {
        assertThat((String) read(result.getResponse().getContentAsString(), "$.code")).isEqualTo(code);
    }

    private RoomReading readingAt(OffsetDateTime ts) {
        return RoomReading.builder().id(UUID.randomUUID()).roomId(roomId).ts(ts).periodS(60)
                .acoustic(AcousticMetrics.empty()).climate(Climate.empty())
                .comfort(ThermalComfort.empty()).occupancy(Occupancy.vacant())
                .quality(DataQuality.unknown()).build();
    }
}
