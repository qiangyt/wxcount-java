CREATE TABLE iam_user (
    id          BIGSERIAL    PRIMARY KEY,
    username    VARCHAR(64)  NOT NULL,
    status      VARCHAR(32)  NOT NULL DEFAULT 'active',
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version     INTEGER      NOT NULL DEFAULT 0,
    deleted_at  TIMESTAMP
);

CREATE UNIQUE INDEX uk_iam_user_username ON iam_user (username) WHERE deleted_at IS NULL;
