package com.example.bt3.service;

import com.example.bt3.model.CartItem;
import com.example.bt3.model.Product;
import com.example.bt3.repository.CartRepository;
import com.example.bt3.repository.ProductRepository;
import com.example.bt3.repository.ShoppingCart;

import java.util.Optional;

public class ShoppingCartService {

    private final ProductRepository productRepository;
    private final CartRepository cartRepository;

    public ShoppingCartService(ProductRepository productRepository, CartRepository cartRepository) {
        this.productRepository = productRepository;
        this.cartRepository = cartRepository;
    }

    public void addProductToCart(String userId, String productId, int quantity) {
        validatePositiveQuantity(quantity);

        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new IllegalArgumentException("Product not found: " + productId));

        ShoppingCart cart = cartRepository.findByUserId(userId)
                .orElseGet(() -> new ShoppingCart(userId));

        int requestedTotal = quantity + cart.findItem(productId)
                .map(CartItem::getQuantity)
                .orElse(0);

        if (product.getStockQuantity() < requestedTotal) {
            throw new IllegalArgumentException("Insufficient stock for product: " + productId);
        }

        Optional<CartItem> existing = cart.findItem(productId);
        if (existing.isPresent()) {
            CartItem item = existing.get();
            item.setQuantity(requestedTotal);
            item.setUnitPrice(product.getPrice());
        } else {
            cart.getItems().add(new CartItem(productId, quantity, product.getPrice()));
        }

        cartRepository.save(cart);
    }

    public void updateProductQuantity(String userId, String productId, int newQuantity) {
        validatePositiveQuantity(newQuantity);

        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new IllegalArgumentException("Product not found: " + productId));

        ShoppingCart cart = cartRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalArgumentException("Cart not found for user: " + userId));

        CartItem item = cart.findItem(productId)
                .orElseThrow(() -> new IllegalArgumentException("Product not in cart: " + productId));

        if (product.getStockQuantity() < newQuantity) {
            throw new IllegalArgumentException("Insufficient stock for product: " + productId);
        }

        item.setQuantity(newQuantity);
        item.setUnitPrice(product.getPrice());
        cartRepository.save(cart);
    }

    public void removeProductFromCart(String userId, String productId) {
        ShoppingCart cart = cartRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalArgumentException("Cart not found for user: " + userId));

        cart.getItems().removeIf(item -> item.getProductId().equals(productId));
        cartRepository.save(cart);
    }

    private void validatePositiveQuantity(int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be positive");
        }
    }
}
