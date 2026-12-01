package com.pe.cloudapi.monitoring.infrastructure.persistence.jdbc;

import com.pe.cloudapi.monitoring.domain.ports.out.SiteAccessRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.HashSet;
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
    public void leave(UUID siteId, UUID userId) {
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

    private Set<UUID> ids(String sql, MapSqlParameterSource params) {
        return new HashSet<>(jdbc.queryForList(sql, params, UUID.class));
    }

    private static MapSqlParameterSource params(UUID siteId, UUID userId) {
        return new MapSqlParameterSource("site", siteId).addValue("user", userId);
    }
}
