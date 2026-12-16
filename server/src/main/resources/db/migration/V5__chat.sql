-- 1:1 거래 채팅: 상품 하나에 구매자 한 명당 방 하나
CREATE TABLE chat_rooms (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    product_id     BIGINT      NOT NULL,
    buyer_id       BIGINT      NOT NULL,
    seller_id      BIGINT      NOT NULL,
    buyer_left     BOOLEAN     NOT NULL DEFAULT FALSE,
    seller_left    BOOLEAN     NOT NULL DEFAULT FALSE,
    last_message_at DATETIME(6),
    created_at     DATETIME(6) NOT NULL,
    updated_at     DATETIME(6) NOT NULL,
    CONSTRAINT uk_chat_rooms_product_buyer UNIQUE (product_id, buyer_id),
    CONSTRAINT fk_chat_rooms_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT fk_chat_rooms_buyer FOREIGN KEY (buyer_id) REFERENCES users (id),
    CONSTRAINT fk_chat_rooms_seller FOREIGN KEY (seller_id) REFERENCES users (id)
);
CREATE INDEX idx_chat_rooms_buyer ON chat_rooms (buyer_id);
CREATE INDEX idx_chat_rooms_seller ON chat_rooms (seller_id);

CREATE TABLE chat_messages (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    room_id    BIGINT       NOT NULL,
    sender_id  BIGINT       NOT NULL,
    message    VARCHAR(1000) NOT NULL,
    type       VARCHAR(10)  NOT NULL,
    is_read    BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at DATETIME(6)  NOT NULL,
    CONSTRAINT fk_chat_messages_room FOREIGN KEY (room_id) REFERENCES chat_rooms (id) ON DELETE CASCADE,
    CONSTRAINT fk_chat_messages_sender FOREIGN KEY (sender_id) REFERENCES users (id)
);
-- 방별 최신 메시지 조회·커서 페이지네이션(id < before)
CREATE INDEX idx_chat_messages_room_id ON chat_messages (room_id, id);

-- 행사·모임 그룹 채팅: 대상 하나에 방 하나(처음 조회할 때 생성)
CREATE TABLE group_chat_rooms (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    target_type VARCHAR(10) NOT NULL,
    target_id   BIGINT      NOT NULL,
    created_at  DATETIME(6) NOT NULL,
    CONSTRAINT uk_group_chat_rooms_target UNIQUE (target_type, target_id)
);

CREATE TABLE group_chat_messages (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    room_id    BIGINT        NOT NULL,
    sender_id  BIGINT        NOT NULL,
    content    VARCHAR(1000) NOT NULL,
    created_at DATETIME(6)   NOT NULL,
    CONSTRAINT fk_group_chat_messages_room FOREIGN KEY (room_id) REFERENCES group_chat_rooms (id) ON DELETE CASCADE,
    CONSTRAINT fk_group_chat_messages_sender FOREIGN KEY (sender_id) REFERENCES users (id)
);
CREATE INDEX idx_group_chat_messages_room_id ON group_chat_messages (room_id, id);
