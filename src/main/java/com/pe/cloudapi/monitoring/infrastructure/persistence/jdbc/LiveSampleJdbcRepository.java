package com.pe.cloudapi.monitoring.infrastructure.persistence.jdbc;

import com.pe.cloudapi.monitoring.domain.model.valueobjects.LiveSample;
import com.pe.cloudapi.monitoring.domain.ports.out.LiveSampleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Una fila por sala que se sobrescribe cada pocos segundos: SQL directo con
 * upsert en vez de una entidad JPA.
 */
@Repository
@RequiredArgsConstructor
public class LiveSampleJdbcRepository implements LiveSampleRepository {

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    public void saveIfNewer(LiveSample sample) {
        jdbc.update("""
                INSERT INTO monitoring.room_live_sample
                    (room_id, sampled_at, received_at, laeq, temp_c, rh_pct, movement, distance_cm)
                VALUES (:room, :sampled, NOW(), :laeq, :temp, :rh, :movement, :distance)
                ON CONFLICT (room_id) DO UPDATE SET
                    sampled_at = EXCLUDED.sampled_at, received_at = EXCLUDED.received_at,
                    laeq = EXCLUDED.laeq, temp_c = EXCLUDED.temp_c, rh_pct = EXCLUDED.rh_pct,
                    movement = EXCLUDED.movement, distance_cm = EXCLUDED.distance_cm
                WHERE monitoring.room_live_sample.sampled_at <= EXCLUDED.sampled_at""",
                new MapSqlParameterSource("room", sample.roomId())
                        .addValue("sampled", sample.sampledAt())
                        .addValue("laeq", sample.laeq())
                        .addValue("temp", sample.tempC())
                        .addValue("rh", sample.rhPct())
                        .addValue("movement", sample.movement())
                        .addValue("distance", sample.distanceCm()));
    }

    @Override
    public Optional<LiveSample> findByRoomId(UUID roomId) {
        return jdbc.query("""
                SELECT room_id, sampled_at, received_at, laeq, temp_c, rh_pct, movement, distance_cm
                FROM monitoring.room_live_sample WHERE room_id = :room""",
                new MapSqlParameterSource("room", roomId), LiveSampleJdbcRepository::sample).stream().findFirst();
    }

    private static LiveSample sample(ResultSet row, int index) throws SQLException {
        return new LiveSample(row.getObject("room_id", UUID.class),
                row.getObject("sampled_at", OffsetDateTime.class), row.getObject("received_at", OffsetDateTime.class),
                row.getObject("laeq", Float.class), row.getObject("temp_c", Float.class),
                row.getObject("rh_pct", Float.class), row.getObject("movement", Boolean.class),
                row.getObject("distance_cm", Float.class));
    }
}
