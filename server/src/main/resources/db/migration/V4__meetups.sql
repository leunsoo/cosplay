-- 소모임. 주최자도 참가자(meetup_members)에 포함한다(프론트 목업과 같이 생성 직후 currentMembers = 1).
CREATE TABLE meetups (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    host_id         BIGINT       NOT NULL,
    title           VARCHAR(50)  NOT NULL,
    description     TEXT         NOT NULL,
    scheduled_at    DATETIME(6)  NOT NULL,
    location        VARCHAR(100) NOT NULL,
    location_detail VARCHAR(200),
    max_members     INT          NOT NULL,
    current_members INT          NOT NULL,
    thumbnail_url   VARCHAR(500),
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    CONSTRAINT fk_meetups_host FOREIGN KEY (host_id) REFERENCES users (id)
);
CREATE INDEX idx_meetups_scheduled_at ON meetups (scheduled_at);

CREATE TABLE meetup_members (
    id        BIGINT AUTO_INCREMENT PRIMARY KEY,
    meetup_id BIGINT      NOT NULL,
    user_id   BIGINT      NOT NULL,
    joined_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_meetup_members UNIQUE (meetup_id, user_id),
    CONSTRAINT fk_meetup_members_meetup FOREIGN KEY (meetup_id) REFERENCES meetups (id) ON DELETE CASCADE,
    CONSTRAINT fk_meetup_members_user FOREIGN KEY (user_id) REFERENCES users (id)
);
