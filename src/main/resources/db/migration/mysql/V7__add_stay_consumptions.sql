CREATE TABLE tb_bar_products
(
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    product_name VARCHAR(40) NOT NULL UNIQUE,
    price DECIMAL(10, 2) NOT NULL CHECK (price > 0),
    stock_quantity INT NOT NULL CHECK (stock_quantity >= 0)
);

CREATE TABLE tb_consumptions
(
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    product_id BIGINT NOT NULL,
    stay_id BIGINT NOT NULL,
    payment_id BIGINT UNIQUE,
    unit_price DECIMAL(10, 2) NOT NULL CHECK (unit_price > 0),
    quantity INT NOT NULL CHECK (quantity > 0),

    CONSTRAINT fk_consumptions_product FOREIGN KEY (product_id) REFERENCES tb_bar_products (id),
    CONSTRAINT fk_consumptions_stay FOREIGN KEY (stay_id) REFERENCES tb_stays (id),
    CONSTRAINT fk_consumptions_payment FOREIGN KEY (payment_id) REFERENCES tb_payments (id)
);
