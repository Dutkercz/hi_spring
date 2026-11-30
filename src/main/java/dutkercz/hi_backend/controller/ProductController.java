package dutkercz.hi_backend.controller;

import dutkercz.hi_backend.dto.product.ProductCreateRequest;
import dutkercz.hi_backend.dto.product.ProductResponseDto;
import dutkercz.hi_backend.dto.product.ProductUpdateRequest;
import dutkercz.hi_backend.service.ProductService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.List;

@RestController
@RequestMapping("/api/v1/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;

    @GetMapping
    public List<ProductResponseDto> listProducts() {
        return productService.listProducts();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductResponseDto createProduct(@RequestBody @Valid ProductCreateRequest request) {
        return productService.createProduct(request);
    }

    @PutMapping("/{productName}")
    @PreAuthorize("hasRole('ADMIN')")
    public ProductResponseDto putProduct(@PathVariable @NotBlank @Size(max = 100) String productName,
                                         @RequestBody @Valid ProductUpdateRequest request) {
        return productService.putProduct(productName, request);
    }
}
