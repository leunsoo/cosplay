CREATE TABLE events (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    title           VARCHAR(100) NOT NULL,
    description     TEXT,
    thumbnail_url   VARCHAR(500) NOT NULL,
    start_date      DATE         NOT NULL,
    end_date        DATE         NOT NULL,
    location        VARCHAR(100) NOT NULL,
    location_detail VARCHAR(200),
    price           INT          NOT NULL,
    category        VARCHAR(30)  NOT NULL,
    recommended     BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL
);
CREATE INDEX idx_events_start_date ON events (start_date);
CREATE INDEX idx_events_end_date ON events (end_date);

CREATE TABLE event_schedules (
    id       BIGINT AUTO_INCREMENT PRIMARY KEY,
    event_id BIGINT       NOT NULL,
    content  VARCHAR(200) NOT NULL,
    date     DATE         NOT NULL,
    time     TIME         NOT NULL,
    CONSTRAINT fk_event_schedules_event FOREIGN KEY (event_id) REFERENCES events (id) ON DELETE CASCADE
);

CREATE TABLE banners (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    display_order INT          NOT NULL,
    image_url     VARCHAR(500) NOT NULL,
    link_url      VARCHAR(500) NOT NULL,
    title         VARCHAR(100) NOT NULL,
    description   VARCHAR(200) NOT NULL,
    event_id      BIGINT       NOT NULL,
    created_at    DATETIME(6)  NOT NULL,
    updated_at    DATETIME(6)  NOT NULL
);

CREATE TABLE notices (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    title      VARCHAR(200) NOT NULL,
    content    TEXT         NOT NULL,
    important  BOOLEAN      NOT NULL DEFAULT FALSE,
    view_count BIGINT       NOT NULL DEFAULT 0,
    created_at DATETIME(6)  NOT NULL,
    updated_at DATETIME(6)  NOT NULL
);
CREATE INDEX idx_notices_list ON notices (important, created_at);
