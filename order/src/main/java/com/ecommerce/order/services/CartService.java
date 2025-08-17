package com.ecommerce.order.services;

import com.ecommerce.order.clients.ProductServiceClient;
import com.ecommerce.order.clients.UserServiceClient;
import com.ecommerce.order.dto.CartItemRequest;
import com.ecommerce.order.dto.ProductRequest;
import com.ecommerce.order.dto.ProductResponse;
import com.ecommerce.order.dto.UserResponse;
import com.ecommerce.order.model.CartItem;
import com.ecommerce.order.repository.CartItemRepository;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class CartService {

    private final CartItemRepository cartItemRepository;
    private final ProductServiceClient  productServiceClient;
    private final UserServiceClient userServiceClient;
    int attempts = 0;

//    @CircuitBreaker(name = "productService",fallbackMethod = "addToCartFallback")
    @Retry(name = "retryBreaker",fallbackMethod = "addToCartFallback")
    public boolean addToCart(String userId, CartItemRequest request) {
        System.out.println("Attempt Count: " + ++attempts );
        // Fetch product details
        ProductResponse productResponse = productServiceClient.getProductDetails(request.getProductId());
        if (productResponse == null || productResponse.getStockQuantity() < request.getQuantity()) {
            return false;
        }

        // Validate user existence
        UserResponse userResponse = userServiceClient.getUserDetails(userId);
        if (userResponse == null) {
            return false;
        }

        // Check if the item already exists in the cart for this user
        CartItem existingCartItem = cartItemRepository.findByUserIdAndProductId(userId, request.getProductId());
        if (existingCartItem != null) {
            // Update the quantity and price (static price here, but you can adjust dynamically)
            existingCartItem.setQuantity(existingCartItem.getQuantity() + request.getQuantity());
            existingCartItem.setPrice(BigDecimal.valueOf(1000.00));
            cartItemRepository.save(existingCartItem);
        } else {
            // Create new cart item
            CartItem cartItem = new CartItem();
            cartItem.setUserId(userId);
            cartItem.setProductId(request.getProductId());
            cartItem.setQuantity(request.getQuantity());
            cartItem.setPrice(BigDecimal.valueOf(1000.00));
            cartItemRepository.save(cartItem);
        }

        // Update product stock by reducing the quantity added to cart
        ProductRequest productRequest = getProductRequest(productResponse, -request.getQuantity());
        productServiceClient.updateProductDetails(Long.valueOf(request.getProductId()), productRequest);

        return true;
    }

    public boolean addToCartFallback(String userId, CartItemRequest request, Exception exception) {
        exception.printStackTrace();
        System.out.println("fallback called");
        return false;
    }

    // Refactored method to handle both increasing and decreasing stock quantities
    private static ProductRequest getProductRequest(ProductResponse productResponse, int quantityAdjustment) {
        ProductRequest productRequest = new ProductRequest();
        productRequest.setName(productResponse.getName());
        productRequest.setDescription(productResponse.getDescription());
        productRequest.setPrice(productResponse.getPrice());
        productRequest.setStockQuantity(productResponse.getStockQuantity() + quantityAdjustment);
        productRequest.setCategory(productResponse.getCategory());
        productRequest.setImageUrl(productResponse.getImageUrl());
        return productRequest;
    }

    public boolean addToCartFallBack(String userId, CartItemRequest request, Exception exception) {
        exception.printStackTrace();
        return false;
    }

    public boolean deleteItemFromCart(String userId, String productId) {
        CartItem cartItem = cartItemRepository.findByUserIdAndProductId(userId, productId);
        if (cartItem != null) {
            // Fetch the current product info
            ProductResponse productResponse = productServiceClient.getProductDetails(productId);
            if (productResponse == null) {
                return false; // Cannot update product stock if product doesn't exist
            }

            // Increase stock quantity by the quantity removed from cart
            ProductRequest productRequest = getProductRequest(productResponse, cartItem.getQuantity());
            productServiceClient.updateProductDetails(Long.parseLong(productId), productRequest);

            // Delete cart item after updating stock
            cartItemRepository.delete(cartItem);
            return true;
        }
        return false;
    }

    public List<CartItem> getCart(String userId) {
        return cartItemRepository.findByUserId(userId);
    }

    public void clearCart(String userId) {
        cartItemRepository.deleteByUserId(userId);
    }
}
