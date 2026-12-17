-- 중고 거래 상품. 삭제는 status = 'DELETED'(소프트 삭제)로 처리해 채팅 등에서 참조가 끊기지 않게 한다.
CREATE TABLE products (
    id                    BIGINT AUTO_INCREMENT PRIMARY KEY,
    seller_id             BIGINT       NOT NULL,
    title                 VARCHAR(50)  NOT NULL,
    price                 INT          NOT NULL,
    description           MEDIUMTEXT,
    main_image_url        VARCHAR(500) NOT NULL,
    price_negotiable      BOOLEAN      NOT NULL,
    shipping_type         VARCHAR(20)  NOT NULL,
    standard_shipping     INT,
    direct_trade_enabled  BOOLEAN      NOT NULL,
    direct_trade_location VARCHAR(100),
    direct_trade_place    VARCHAR(100),
    status                VARCHAR(20)  NOT NULL,
    view_count            INT          NOT NULL DEFAULT 0,
    favorite_count        INT          NOT NULL DEFAULT 0,
    created_at            DATETIME(6)  NOT NULL,
    updated_at            DATETIME(6)  NOT NULL,
    CONSTRAINT fk_products_seller FOREIGN KEY (seller_id) REFERENCES users (id)
);
CREATE INDEX idx_products_status_created ON products (status, created_at);
CREATE INDEX idx_products_seller_created ON products (seller_id, created_at);
