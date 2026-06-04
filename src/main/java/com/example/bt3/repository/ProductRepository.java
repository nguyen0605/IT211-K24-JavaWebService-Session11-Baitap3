package com.example.bt3.repository;

import com.example.bt3.model.Product;

import java.util.Optional;

public interface ProductRepository {

    Optional<Product> findById(String productId);
}
