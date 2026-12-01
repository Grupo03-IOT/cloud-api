-- Una credencial de Edge queda atada a un local: solo puede enviar lecturas,
-- latidos y alertas de ese local. NULL = credencial anterior sin atar, que el
-- administrador de la plataforma puede reemplazar.
ALTER TABLE iam.api_credential ADD COLUMN site_code VARCHAR(64);

-- Las credenciales existentes se atan al local donde ya informa su Edge
-- (el latido del Edge usa el mismo código que su credencial).
DO $$
BEGIN
    IF to_regclass('monitoring.gateway') IS NOT NULL THEN
        UPDATE iam.api_credential c
        SET site_code = s.code
        FROM monitoring.gateway g
        JOIN monitoring.site s ON s.id = g.site_id
        WHERE LOWER(g.code) = LOWER(c.code)
          AND g.deleted_at IS NULL
          AND c.site_code IS NULL;
    END IF;
END $$;
