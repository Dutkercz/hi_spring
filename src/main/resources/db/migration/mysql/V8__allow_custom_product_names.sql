ALTER TABLE tb_bar_products
    MODIFY product_name VARCHAR(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_ci NOT NULL;

UPDATE tb_bar_products SET product_name = 'Água com gás' WHERE product_name = 'SPARKLING_WATER';
UPDATE tb_bar_products SET product_name = 'Água sem gás' WHERE product_name = 'STILL_WATER';
UPDATE tb_bar_products SET product_name = 'Coca-Cola lata' WHERE product_name = 'SODA';
