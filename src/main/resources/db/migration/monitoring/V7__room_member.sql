-- Un miembro ocupa una sola sala a la vez. Al unirse a una sala también queda
-- como miembro de su coworking (monitoring.site_member), así su administrador
-- lo ve en la lista de miembros. user_id no lleva FK: la cuenta vive en iam.

CREATE TABLE monitoring.room_member (
    user_id   UUID        PRIMARY KEY,
    room_id   UUID        NOT NULL REFERENCES monitoring.room (id) ON DELETE CASCADE,
    joined_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX ix_room_member_room ON monitoring.room_member (room_id);
