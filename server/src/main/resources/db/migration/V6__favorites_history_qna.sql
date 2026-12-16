-- 찜(상품·행사·모임), 최근 본 상품, 최근 검색어, 1:1 문의(Q&A)

CREATE TABLE favorite_products (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT      NOT NULL,
    product_id BIGINT      NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_favorite_products UNIQUE (user_id, product_id),
    CONSTRAINT fk_favorite_products_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_favorite_products_product FOREIGN KEY (product_id) REFERENCES products (id)
);

CREATE TABLE favorite_events (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT      NOT NULL,
    event_id   BIGINT      NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_favorite_events UNIQUE (user_id, event_id),
    CONSTRAINT fk_favorite_events_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_favorite_events_event FOREIGN KEY (event_id) REFERENCES events (id) ON DELETE CASCADE
);

CREATE TABLE favorite_meetups (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT      NOT NULL,
    meetup_id  BIGINT      NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_favorite_meetups UNIQUE (user_id, meetup_id),
    CONSTRAINT fk_favorite_meetups_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_favorite_meetups_meetup FOREIGN KEY (meetup_id) REFERENCES meetups (id) ON DELETE CASCADE
);

CREATE TABLE recently_viewed_products (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT      NOT NULL,
    product_id BIGINT      NOT NULL,
    viewed_at  DATETIME(6) NOT NULL,
    CONSTRAINT uk_recently_viewed UNIQUE (user_id, product_id),
    CONSTRAINT fk_recently_viewed_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_recently_viewed_product FOREIGN KEY (product_id) REFERENCES products (id)
);
CREATE INDEX idx_recently_viewed_user_time ON recently_viewed_products (user_id, viewed_at);

CREATE TABLE search_keywords (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT      NOT NULL,
    keyword     VARCHAR(50) NOT NULL,
    searched_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_search_keywords UNIQUE (user_id, keyword),
    CONSTRAINT fk_search_keywords_user FOREIGN KEY (user_id) REFERENCES users (id)
);
CREATE INDEX idx_search_keywords_user_time ON search_keywords (user_id, searched_at);

CREATE TABLE qna_posts (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    author_id   BIGINT        NOT NULL,
    title       VARCHAR(100)  NOT NULL,
    content     VARCHAR(2000) NOT NULL,
    answer      VARCHAR(2000) NULL,
    answered_at DATETIME(6)   NULL,
    created_at  DATETIME(6)   NOT NULL,
    updated_at  DATETIME(6)   NOT NULL,
    CONSTRAINT fk_qna_posts_author FOREIGN KEY (author_id) REFERENCES users (id)
);
