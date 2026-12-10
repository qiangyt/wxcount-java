CREATE TABLE plt_tenant (
    id                 BIGSERIAL    PRIMARY KEY,
    code               VARCHAR(64)  NOT NULL,
    name               VARCHAR(255) NOT NULL,
    status             VARCHAR(32)  NOT NULL DEFAULT 'active',
    created_at         TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version            INTEGER      NOT NULL DEFAULT 0,
    deleted_at         TIMESTAMP
);

CREATE UNIQUE INDEX uk_plt_tenant_code ON plt_tenant (code) WHERE deleted_at IS NULL;

CREATE TABLE tangka_infra_location (
    tenant_id          VARCHAR(64)  PRIMARY KEY,
    db_schema          VARCHAR(255) NOT NULL,
    es_index_prefix    VARCHAR(255) NOT NULL,
    minio_bucket       VARCHAR(255) NOT NULL,
    redis_prefix       VARCHAR(255) NOT NULL,
    hatchet_tenant_key VARCHAR(255) NOT NULL,
    hatchet_tenant_id  VARCHAR(36),
    hatchet_token      TEXT,
    created_at         TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);
