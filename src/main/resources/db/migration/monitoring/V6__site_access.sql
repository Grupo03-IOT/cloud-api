-- Cada coworking (local) tiene sus administradores y sus miembros.
-- Un administrador de coworking solo ve los locales que administra; el
-- administrador de la plataforma (rol PLATFORM_ADMIN) ve todos.
-- user_id no lleva FK: la cuenta vive en el contexto iam.

CREATE TABLE monitoring.site_admin (
    site_id    UUID        NOT NULL REFERENCES monitoring.site (id) ON DELETE CASCADE,
    user_id    UUID        NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (site_id, user_id)
);

CREATE INDEX ix_site_admin_user ON monitoring.site_admin (user_id);

-- Un miembro se une a un coworking desde sus salas; así aparece en la lista
-- de miembros de ese coworking y su administrador puede gestionarlo.
CREATE TABLE monitoring.site_member (
    site_id    UUID        NOT NULL REFERENCES monitoring.site (id) ON DELETE CASCADE,
    user_id    UUID        NOT NULL,
    joined_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (site_id, user_id)
);

CREATE INDEX ix_site_member_user ON monitoring.site_member (user_id);

-- Los locales que ya existían pasan a la cuenta admin@sensework.test, si existe.
DO $$
BEGIN
    IF to_regclass('iam.user_account') IS NOT NULL THEN
        INSERT INTO monitoring.site_admin (site_id, user_id)
        SELECT s.id, u.id
        FROM monitoring.site s
        JOIN iam.user_account u
          ON LOWER(u.email) = 'admin@sensework.test' AND u.deleted_at IS NULL
        WHERE s.deleted_at IS NULL
        ON CONFLICT DO NOTHING;
    END IF;
END $$;
