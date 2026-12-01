package com.pe.cloudapi.monitoring.infrastructure.persistence.jdbc;

import com.pe.cloudapi.monitoring.domain.model.valueobjects.RoomMembership;
import com.pe.cloudapi.monitoring.domain.ports.out.SiteAccessRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Tablas de relación sin comportamiento propio: se consultan con SQL directo
 * en vez de modelarse como entidades JPA.
 */
@Repository
@RequiredArgsConstructor
public class SiteAccessJdbcRepository implements SiteAccessRepository {

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    public Set<UUID> siteIdsAdministeredBy(UUID userId) {
        return ids("""
                SELECT a.site_id FROM monitoring.site_admin a
                JOIN monitoring.site s ON s.id = a.site_id AND s.deleted_at IS NULL
                WHERE a.user_id = :user""", new MapSqlParameterSource("user", userId));
    }

    @Override
    public void addAdmin(UUID siteId, UUID userId) {
        jdbc.update("""
                INSERT INTO monitoring.site_admin (site_id, user_id) VALUES (:site, :user)
                ON CONFLICT DO NOTHING""", params(siteId, userId));
    }

    @Override
    public Set<UUID> siteIdsJoinedBy(UUID userId) {
        return ids("""
                SELECT m.site_id FROM monitoring.site_member m
                JOIN monitoring.site s ON s.id = m.site_id AND s.deleted_at IS NULL
                WHERE m.user_id = :user""", new MapSqlParameterSource("user", userId));
    }

    @Override
    public void join(UUID siteId, UUID userId) {
        jdbc.update("""
                INSERT INTO monitoring.site_member (site_id, user_id) VALUES (:site, :user)
                ON CONFLICT DO NOTHING""", params(siteId, userId));
    }

    @Override
    @Transactional
    public void leave(UUID siteId, UUID userId) {
        // Quien deja el coworking deja también la sala que ocupaba en él.
        jdbc.update("""
                DELETE FROM monitoring.room_member m USING monitoring.room r
                WHERE m.room_id = r.id AND r.site_id = :site AND m.user_id = :user""", params(siteId, userId));
        jdbc.update("DELETE FROM monitoring.site_member WHERE site_id = :site AND user_id = :user",
                params(siteId, userId));
    }

    @Override
    public Set<UUID> peopleOfSites(Collection<UUID> siteIds) {
        if (siteIds.isEmpty()) {
            return Set.of();
        }
        return ids("""
                SELECT user_id FROM monitoring.site_admin WHERE site_id IN (:sites)
                UNION
                SELECT user_id FROM monitoring.site_member WHERE site_id IN (:sites)""",
                new MapSqlParameterSource("sites", siteIds));
    }

    @Override
    public Set<UUID> membersOfSites(Collection<UUID> siteIds) {
        if (siteIds.isEmpty()) {
            return Set.of();
        }
        return ids("SELECT user_id FROM monitoring.site_member WHERE site_id IN (:sites)",
                new MapSqlParameterSource("sites", siteIds));
    }

    @Override
    public Optional<RoomMembership> roomJoinedBy(UUID userId) {
        return jdbc.query(ROOM_MEMBERS + " AND m.user_id = :user",
                new MapSqlParameterSource("user", userId), SiteAccessJdbcRepository::membership).stream().findFirst();
    }

    @Override
    @Transactional
    public void joinRoom(UUID siteId, UUID roomId, UUID userId) {
        var params = params(siteId, userId).addValue("room", roomId);
        jdbc.update("""
                INSERT INTO monitoring.room_member (user_id, room_id) VALUES (:user, :room)
                ON CONFLICT (user_id) DO UPDATE SET room_id = EXCLUDED.room_id, joined_at = NOW()
                WHERE monitoring.room_member.room_id <> EXCLUDED.room_id""", params);
        jdbc.update("DELETE FROM monitoring.site_member WHERE user_id = :user AND site_id <> :site", params);
        join(siteId, userId);
    }

    @Override
    @Transactional
    public void leaveRoom(UUID userId) {
        roomJoinedBy(userId).ifPresent(membership -> leave(membership.siteId(), userId));
        jdbc.update("DELETE FROM monitoring.room_member WHERE user_id = :user", new MapSqlParameterSource("user", userId));
    }

    @Override
    public List<RoomMembership> roomMembersOfSites(Collection<UUID> siteIds) {
        if (siteIds.isEmpty()) {
            return List.of();
        }
        return jdbc.query(ROOM_MEMBERS + " AND r.site_id IN (:sites) ORDER BY m.joined_at",
                new MapSqlParameterSource("sites", siteIds), SiteAccessJdbcRepository::membership);
    }

    /** Solo cuentan las salas y los coworkings que siguen activos. */
    private static final String ROOM_MEMBERS = """
            SELECT m.user_id, m.room_id, r.site_id, m.joined_at FROM monitoring.room_member m
            JOIN monitoring.room r ON r.id = m.room_id AND r.deleted_at IS NULL
            JOIN monitoring.site s ON s.id = r.site_id AND s.deleted_at IS NULL
            WHERE TRUE""";

    private static RoomMembership membership(ResultSet row, int index) throws SQLException {
        return new RoomMembership(row.getObject("user_id", UUID.class), row.getObject("room_id", UUID.class),
                row.getObject("site_id", UUID.class), row.getObject("joined_at", OffsetDateTime.class));
    }

    private Set<UUID> ids(String sql, MapSqlParameterSource params) {
        return new HashSet<>(jdbc.queryForList(sql, params, UUID.class));
    }

    private static MapSqlParameterSource params(UUID siteId, UUID userId) {
        return new MapSqlParameterSource("site", siteId).addValue("user", userId);
    }
}
