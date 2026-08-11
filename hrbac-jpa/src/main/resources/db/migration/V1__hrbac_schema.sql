-- Wild Diary HRBAC — neutral schema (V1).
-- Tables are intentionally free of tenant, organization, or domain-specific
-- concepts. principal_id has NO foreign key so adopters can wire their
-- own principal table via HrbacSchemaCustomizer or by adding a FK
-- after migration.

CREATE TABLE hrbac_permission (
    code          VARCHAR(128) PRIMARY KEY,
    description   VARCHAR(512) NOT NULL,
    scope         VARCHAR(64)  NOT NULL,
    ui_surface    VARCHAR(128),
    display_order INT NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE hrbac_role (
    id            UUID PRIMARY KEY,
    scope_id      UUID,
    code          VARCHAR(64)  NOT NULL,
    display_name  VARCHAR(255) NOT NULL,
    origin        VARCHAR(16)  NOT NULL DEFAULT 'SYSTEM',
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_hrbac_role_origin CHECK (origin IN ('SYSTEM', 'CUSTOM'))
);

-- Unique role code within a scope. NULL scope_id means "global"; use
-- COALESCE so the partial unique index covers global rows.
CREATE UNIQUE INDEX uq_hrbac_role_scope_code
    ON hrbac_role (COALESCE(scope_id, '00000000-0000-0000-0000-000000000000'), code);

CREATE INDEX idx_hrbac_role_scope ON hrbac_role (scope_id);

CREATE TABLE hrbac_role_parent (
    child_id   UUID NOT NULL REFERENCES hrbac_role (id) ON DELETE CASCADE,
    parent_id  UUID NOT NULL REFERENCES hrbac_role (id) ON DELETE CASCADE,
    PRIMARY KEY (child_id, parent_id),
    CONSTRAINT chk_hrbac_role_parent_distinct CHECK (child_id <> parent_id)
);

CREATE TABLE hrbac_role_permission (
    role_id         UUID NOT NULL REFERENCES hrbac_role (id) ON DELETE CASCADE,
    permission_code VARCHAR(128) NOT NULL REFERENCES hrbac_permission (code) ON DELETE CASCADE,
    PRIMARY KEY (role_id, permission_code)
);

CREATE TABLE hrbac_principal_role (
    principal_id UUID NOT NULL,
    role_id      UUID NOT NULL REFERENCES hrbac_role (id) ON DELETE CASCADE,
    assigned_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (principal_id, role_id)
);

CREATE INDEX idx_hrbac_principal_role_role ON hrbac_principal_role (role_id);
