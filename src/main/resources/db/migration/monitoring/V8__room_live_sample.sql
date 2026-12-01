-- Última muestra en vivo de cada sala: el Edge la envía cada pocos segundos,
-- además de los minutos agregados. Solo se guarda la más reciente por sala; los
-- históricos, las alertas y los reportes siguen saliendo de los minutos.

CREATE TABLE monitoring.room_live_sample (
    room_id     UUID        PRIMARY KEY REFERENCES monitoring.room (id) ON DELETE CASCADE,
    sampled_at  TIMESTAMPTZ NOT NULL,
    received_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    laeq        REAL,
    temp_c      REAL,
    rh_pct      REAL,
    movement    BOOLEAN,
    distance_cm REAL
);
