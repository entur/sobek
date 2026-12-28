-- Image database (GraphQL only, not in NeTEx): SVG images of image types. Both are versioned.
-- An image type is shared by all organisations. An image belongs to the data owner SHARED (used by everyone) or to an
-- organisation (used by that organisation instead of the shared one).
CREATE TABLE image_type
(
    id                BIGINT       NOT NULL PRIMARY KEY,
    netex_id          VARCHAR(255),
    changed           TIMESTAMP(6) WITH TIME ZONE,
    created           TIMESTAMP(6) WITH TIME ZONE,
    from_date         TIMESTAMP(6) WITH TIME ZONE,
    to_date           TIMESTAMP(6) WITH TIME ZONE,
    version           BIGINT       NOT NULL,
    changed_by        VARCHAR(255),
    version_comment   VARCHAR(255),
    code              VARCHAR(100) NOT NULL,
    name_lang         VARCHAR(5),
    name_value        VARCHAR(255),
    description_lang  VARCHAR(5),
    description_value TEXT
);

CREATE INDEX idx_image_type_netex_id ON image_type (netex_id);
ALTER TABLE image_type ADD CONSTRAINT uq_image_type_netex_id_version UNIQUE (netex_id, version);
CREATE UNIQUE INDEX uq_image_type_code_current ON image_type (code) WHERE to_date IS NULL;

CREATE TABLE image_type_key_values
(
    image_type_id BIGINT NOT NULL REFERENCES image_type (id),
    key_values_id BIGINT NOT NULL UNIQUE REFERENCES key_value (id)
);

CREATE TABLE image
(
    id              BIGINT       NOT NULL PRIMARY KEY,
    netex_id        VARCHAR(255),
    changed         TIMESTAMP(6) WITH TIME ZONE,
    created         TIMESTAMP(6) WITH TIME ZONE,
    from_date       TIMESTAMP(6) WITH TIME ZONE,
    to_date         TIMESTAMP(6) WITH TIME ZONE,
    version         BIGINT       NOT NULL,
    changed_by      VARCHAR(255),
    version_comment VARCHAR(255),
    image_type_ref  VARCHAR(100) NOT NULL,
    data_owner_ref  VARCHAR(255) NOT NULL,
    svg             TEXT         NOT NULL
);

CREATE INDEX idx_image_netex_id ON image (netex_id);
ALTER TABLE image ADD CONSTRAINT uq_image_netex_id_version UNIQUE (netex_id, version);
CREATE UNIQUE INDEX uq_image_current ON image (image_type_ref, data_owner_ref) WHERE to_date IS NULL;

CREATE TABLE image_key_values
(
    image_id      BIGINT NOT NULL REFERENCES image (id),
    key_values_id BIGINT NOT NULL UNIQUE REFERENCES key_value (id)
);

-- Hibernate id sequences (sequence per table, increment 10)
CREATE SEQUENCE IF NOT EXISTS image_type_seq START WITH 1 INCREMENT BY 10 CACHE 1;
CREATE SEQUENCE IF NOT EXISTS image_seq START WITH 1 INCREMENT BY 10 CACHE 1;

-- NeTEx id sequences
CREATE SEQUENCE IF NOT EXISTS netex_image_type_seq START WITH 1 INCREMENT BY 1 CACHE 1;
CREATE SEQUENCE IF NOT EXISTS netex_image_seq START WITH 1 INCREMENT BY 1 CACHE 1;
