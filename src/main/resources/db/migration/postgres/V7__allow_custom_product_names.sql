ALTER TABLE tb_bar_products ALTER COLUMN product_name TYPE VARCHAR(100);

UPDATE tb_bar_products SET product_name = 'Água com gás' WHERE product_name = 'SPARKLING_WATER';
UPDATE tb_bar_products SET product_name = 'Água sem gás' WHERE product_name = 'STILL_WATER';
UPDATE tb_bar_products SET product_name = 'Coca-Cola lata' WHERE product_name = 'SODA';

CREATE UNIQUE INDEX uq_bar_product_name_ci ON tb_bar_products (LOWER(product_name));
