-- 회원과 인증(리프레시 토큰). 탈퇴는 개인정보를 비우는 소프트 삭제로 처리한다.
CREATE TABLE users (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    uuid              VARCHAR(36)  NOT NULL,
    provider          VARCHAR(20)  NOT NULL,
    provider_id       VARCHAR(100),
    role              VARCHAR(20)  NOT NULL,
    nickname          VARCHAR(30),
    name              VARCHAR(30),
    gender            VARCHAR(10),
    phone             VARCHAR(20),
    birth_date        VARCHAR(10),
    email             VARCHAR(100),
    profile_image_uri VARCHAR(500),
    introduction      VARCHAR(500),
    social_link       VARCHAR(300),
    deleted_at        DATETIME(6),
    created_at        DATETIME(6)  NOT NULL,
    updated_at        DATETIME(6)  NOT NULL,
    CONSTRAINT uk_users_uuid UNIQUE (uuid),
    CONSTRAINT uk_users_provider UNIQUE (provider, provider_id),
    CONSTRAINT uk_users_nickname UNIQUE (nickname)
);

-- 리프레시 토큰은 원문 대신 SHA-256 해시만 저장한다. 재발급 때마다 회전(삭제 후 새로 발급)한다.
CREATE TABLE refresh_tokens (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT      NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_refresh_tokens_hash UNIQUE (token_hash),
    CONSTRAINT fk_refresh_tokens_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id);
