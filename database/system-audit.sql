CREATE TABLE IF NOT EXISTS user_permission_grants (
    user_id bigint NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    permission varchar(255) NOT NULL,
    PRIMARY KEY (user_id, permission)
);

CREATE TABLE IF NOT EXISTS system_activity (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    occurred_at timestamptz NOT NULL DEFAULT now(),
    actor varchar(255),
    actor_role varchar(80),
    method varchar(12) NOT NULL,
    route varchar(500) NOT NULL,
    target varchar(255),
    status integer NOT NULL,
    detail varchar(1500)
);
CREATE INDEX IF NOT EXISTS system_activity_recent ON system_activity (occurred_at DESC, id DESC);
