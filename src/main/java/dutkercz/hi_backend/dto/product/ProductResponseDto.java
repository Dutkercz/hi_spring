package dutkercz.hi_backend.dto.product;

import dutkercz.hi_backend.model.Product;

import java.math.BigDecimal;

public record ProductResponseDto(Long id, String productName, BigDecimal price, Integer stockQuantity) {
    public ProductResponseDto(Product product) {
        this(product.getId(), product.getProductName(), product.getPrice(), product.getStockQuantity());
    }
}
