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
