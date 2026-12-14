CREATE TABLE IF NOT EXISTS user_permission_restrictions (
    user_id bigint NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    permission varchar(255) NOT NULL,
    PRIMARY KEY (user_id, permission)
);
