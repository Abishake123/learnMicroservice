package com.shoplite.catalog.product;

import com.shoplite.catalog.common.ConflictException;
import com.shoplite.catalog.common.NotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ProductService {

    private final ProductRepository repository;

    public ProductService(ProductRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public Page<ProductResponse> list(Pageable pageable) {
        return repository.findAll(pageable).map(ProductResponse::from);
    }

    @Transactional(readOnly = true)
    public ProductResponse get(Long id) {
        return ProductResponse.from(find(id));
    }

    public ProductResponse create(ProductRequest req) {
        if (repository.existsBySku(req.sku())) {
            throw new ConflictException("Product with sku '" + req.sku() + "' already exists");
        }
        return ProductResponse.from(
                repository.save(new Product(req.sku(), req.name(), req.description(), req.price(), req.stock())));
    }

    public ProductResponse update(Long id, ProductRequest req) {
        Product p = find(id);
        p.update(req.name(), req.description(), req.price(), req.stock()); // sku is immutable
        return ProductResponse.from(p);
    }

    public void delete(Long id) {
        repository.delete(find(id));
    }

    private Product find(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new NotFoundException("Product " + id + " not found"));
    }
}
