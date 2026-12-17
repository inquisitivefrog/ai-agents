-- Zoo schema. Portable between MySQL 8.4 and H2 (MODE=MySQL) used for local runs/tests.

-- An exhibit: one species, one ticket-sensing station. Its area on the map is its animal_type.
CREATE TABLE attraction_site (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    code        VARCHAR(64)  NOT NULL,
    name        VARCHAR(128) NOT NULL,
    animal_type VARCHAR(32)  NOT NULL,
    trail_order INT          NOT NULL,
    CONSTRAINT uk_site_code UNIQUE (code)
);

CREATE TABLE animal (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    site_id     BIGINT       NOT NULL,
    name        VARCHAR(64)  NOT NULL,
    species     VARCHAR(128) NOT NULL,
    image_name  VARCHAR(64)  NOT NULL,
    active      BOOLEAN      NOT NULL,
    acquired_at DATETIME(6)  NOT NULL,
    sold_at     DATETIME(6),
    CONSTRAINT fk_animal_site FOREIGN KEY (site_id) REFERENCES attraction_site (id)
);
CREATE INDEX ix_animal_site_active ON animal (site_id, active);

CREATE TABLE ticket (
    id            VARCHAR(36) PRIMARY KEY,
    ticket_type   VARCHAR(16) NOT NULL,
    price_cents   INT         NOT NULL,
    purchased_at  DATETIME(6) NOT NULL,
    valid_on      DATE        NOT NULL,
    favorite_type VARCHAR(32)
);
CREATE INDEX ix_ticket_valid_on ON ticket (valid_on);

CREATE TABLE visit (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    ticket_id  VARCHAR(36) NOT NULL,
    site_id    BIGINT      NOT NULL,
    visited_at DATETIME(6) NOT NULL
);
CREATE INDEX ix_visit_ticket ON visit (ticket_id);
CREATE INDEX ix_visit_time ON visit (visited_at);

CREATE TABLE care_event (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    site_id      BIGINT       NOT NULL,
    animal_id    BIGINT,
    care_type    VARCHAR(32)  NOT NULL,
    keeper       VARCHAR(64)  NOT NULL,
    notes        VARCHAR(512),
    performed_at DATETIME(6)  NOT NULL
);
CREATE INDEX ix_care_site_time ON care_event (site_id, performed_at);

CREATE TABLE site_counter (
    site_id      BIGINT PRIMARY KEY,
    create_count BIGINT NOT NULL DEFAULT 0,
    read_count   BIGINT NOT NULL DEFAULT 0,
    update_count BIGINT NOT NULL DEFAULT 0,
    delete_count BIGINT NOT NULL DEFAULT 0,
    search_count BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_counter_site FOREIGN KEY (site_id) REFERENCES attraction_site (id)
);

-- One row per favorite-type selection on the map (append-only, like visit: no hot counter rows).
CREATE TABLE favorite_selection (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    animal_type VARCHAR(32) NOT NULL,
    ticket_id   VARCHAR(36),
    selected_at DATETIME(6) NOT NULL
);
CREATE INDEX ix_favorite_type_time ON favorite_selection (animal_type, selected_at);
