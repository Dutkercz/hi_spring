package dutkercz.hi_backend.service;

import dutkercz.hi_backend.dto.product.ProductCreateRequest;
import dutkercz.hi_backend.dto.product.ProductResponseDto;
import dutkercz.hi_backend.dto.product.ProductUpdateRequest;
import dutkercz.hi_backend.exceptions.ResourceExistsException;
import dutkercz.hi_backend.model.Product;
import dutkercz.hi_backend.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductRepository productRepository;

    public List<ProductResponseDto> listProducts() {
        return productRepository.findAllByOrderByIdAsc().stream().map(ProductResponseDto::new).toList();
    }

    @Transactional
    public ProductResponseDto createProduct(ProductCreateRequest request) {
        return saveProduct(new Product(null, request.productName().strip(), request.price(), request.stockQuantity()));
    }

    @Transactional
    public ProductResponseDto putProduct(String productName, ProductUpdateRequest request) {
        String requestedName = productName.strip();
        String name = switch (requestedName) {
            case "SPARKLING_WATER" -> "Água com gás";
            case "STILL_WATER" -> "Água sem gás";
            case "SODA" -> "Coca-Cola lata";
            default -> requestedName;
        };
        var existing = productRepository.findByProductNameIgnoreCase(requestedName);
        if (!name.equals(requestedName)) {
            existing = existing.or(() -> productRepository.findByProductNameIgnoreCase(name));
        }
        var product = existing.orElseGet(() -> new Product(null, name, request.price(), request.stockQuantity()));
        product.setPrice(request.price());
        product.setStockQuantity(request.stockQuantity());
        return saveProduct(product);
    }

    private ProductResponseDto saveProduct(Product product) {
        try {
            return new ProductResponseDto(productRepository.saveAndFlush(product));
        } catch (DataIntegrityViolationException e) {
            throw new ResourceExistsException("Já existe um produto com esse nome");
        }
    }
}
