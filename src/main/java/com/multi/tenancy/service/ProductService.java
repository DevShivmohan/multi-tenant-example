package com.multi.tenancy.service;

import com.multi.tenancy.context.TenantContext;
import com.multi.tenancy.entity.Product;
import com.multi.tenancy.exception.InsufficientStockException;
import com.multi.tenancy.exception.ResourceNotFoundException;
import com.multi.tenancy.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ProductService {

    private static final Logger log = LoggerFactory.getLogger(ProductService.class);

    private final ProductRepository productRepository;

    public ProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    /**
     * Read-only transaction — allows database to optimize (no dirty checks, no flush).
     */
    @Transactional(readOnly = true)
    public List<Product> findAll() {
        log.debug("[tenant={}] Fetching all products", TenantContext.getTenantId());
        return productRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Product findById(Long id) {
        return productRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));
    }

    @Transactional(readOnly = true)
    public List<Product> findInStock() {
        return productRepository.findAllInStock();
    }

    /**
     * Standard write transaction with default REQUIRED propagation.
     * Rolls back automatically on any RuntimeException.
     */
    @Transactional(propagation = Propagation.REQUIRED)
    public Product create(Product product) {
        log.info("[tenant={}] Creating product: {}", TenantContext.getTenantId(), product.getName());
        return productRepository.save(product);
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public Product update(Long id, Product updated) {
        Product existing = findById(id);
        existing.setName(updated.getName());
        existing.setDescription(updated.getDescription());
        existing.setPrice(updated.getPrice());
        existing.setStock(updated.getStock());
        return productRepository.save(existing);
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public void delete(Long id) {
        Product product = findById(id);
        productRepository.delete(product);
        log.info("[tenant={}] Deleted product id={}", TenantContext.getTenantId(), id);
    }

    /**
     * Stock adjustment — uses REPEATABLE_READ to prevent lost-update anomaly
     * when concurrent requests decrement stock.
     */
    @Transactional(
        propagation = Propagation.REQUIRED,
        isolation = Isolation.REPEATABLE_READ
    )
    public Product adjustStock(Long productId, int delta) {
        Product product = findById(productId);
        int newStock = product.getStock() + delta;

        if (newStock < 0) {
            throw new InsufficientStockException(
                "Insufficient stock for product " + productId +
                ". Available: " + product.getStock() + ", requested: " + (-delta)
            );
        }

        product.setStock(newStock);
        return productRepository.save(product);
    }
}
