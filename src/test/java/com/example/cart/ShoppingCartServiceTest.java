package com.example.cart;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ShoppingCartServiceTest {

    private static final String USER_A = "user-a";
    private static final String PRODUCT_X = "product-x";

    @Mock
    private ProductRepository productRepository;

    @Mock
    private CartRepository cartRepository;

    @InjectMocks
    private ShoppingCartService shoppingCartService;

    private Product productX;
    private ShoppingCart existingCart;

    @BeforeEach
    void setUp() {
        productX = new Product(PRODUCT_X, "Product X", 100_000, 10);
        existingCart = new ShoppingCart(USER_A);
        existingCart.getItems().add(new CartItem(PRODUCT_X, 5, 100_000));
    }

    @Test
    @DisplayName("Happy path: thêm sản phẩm vào giỏ đã tồn tại")
    void shouldAddProductToExistingCart() {
        when(productRepository.findById(PRODUCT_X)).thenReturn(Optional.of(productX));
        when(cartRepository.findByUserId(USER_A)).thenReturn(Optional.of(existingCart));
        when(cartRepository.save(any(ShoppingCart.class))).thenAnswer(inv -> inv.getArgument(0));

        shoppingCartService.addProductToCart(USER_A, PRODUCT_X, 2);

        ArgumentCaptor<ShoppingCart> captor = ArgumentCaptor.forClass(ShoppingCart.class);
        verify(cartRepository).save(captor.capture());
        CartItem item = captor.getValue().findItem(PRODUCT_X).orElseThrow();
        assertThat(item.getQuantity()).isEqualTo(7);
        assertThat(item.getUnitPrice()).isEqualTo(100_000);
    }

    @Test
    @DisplayName("Happy path: tự tạo giỏ mới khi user chưa có giỏ")
    void shouldCreateCartWhenUserHasNoCart() {
        when(productRepository.findById(PRODUCT_X)).thenReturn(Optional.of(productX));
        when(cartRepository.findByUserId("new-user")).thenReturn(Optional.empty());
        when(cartRepository.save(any(ShoppingCart.class))).thenAnswer(inv -> inv.getArgument(0));

        shoppingCartService.addProductToCart("new-user", PRODUCT_X, 3);

        ArgumentCaptor<ShoppingCart> captor = ArgumentCaptor.forClass(ShoppingCart.class);
        verify(cartRepository).save(captor.capture());
        ShoppingCart saved = captor.getValue();
        assertThat(saved.getUserId()).isEqualTo("new-user");
        assertThat(saved.getItems()).hasSize(1);
        assertThat(saved.getItems().get(0).getQuantity()).isEqualTo(3);
    }

    @Test
    @DisplayName("Happy path: cập nhật số lượng hợp lệ")
    void shouldUpdateQuantityWithCurrentPrice() {
        productX.setPrice(120_000);
        when(productRepository.findById(PRODUCT_X)).thenReturn(Optional.of(productX));
        when(cartRepository.findByUserId(USER_A)).thenReturn(Optional.of(existingCart));
        when(cartRepository.save(any(ShoppingCart.class))).thenAnswer(inv -> inv.getArgument(0));

        shoppingCartService.updateProductQuantity(USER_A, PRODUCT_X, 6);

        CartItem item = existingCart.findItem(PRODUCT_X).orElseThrow();
        assertThat(item.getQuantity()).isEqualTo(6);
        assertThat(item.getUnitPrice()).isEqualTo(120_000);
        verify(cartRepository).save(existingCart);
    }

    @Test
    @DisplayName("Happy path: xóa sản phẩm khỏi giỏ")
    void shouldRemoveProductFromCart() {
        when(cartRepository.findByUserId(USER_A)).thenReturn(Optional.of(existingCart));
        when(cartRepository.save(any(ShoppingCart.class))).thenAnswer(inv -> inv.getArgument(0));

        shoppingCartService.removeProductFromCart(USER_A, PRODUCT_X);

        assertThat(existingCart.getItems()).isEmpty();
        verify(cartRepository).save(existingCart);
    }

    @Test
    @DisplayName("Unhappy path: thêm vượt tồn kho")
    void shouldRejectAddWhenInsufficientStock() {
        when(productRepository.findById(PRODUCT_X)).thenReturn(Optional.of(productX));
        when(cartRepository.findByUserId(USER_A)).thenReturn(Optional.of(existingCart));

        assertThatThrownBy(() -> shoppingCartService.addProductToCart(USER_A, PRODUCT_X, 6))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Insufficient stock");

        verify(cartRepository, never()).save(any());
    }

    @Test
    @DisplayName("Unhappy path: số lượng không dương khi thêm")
    void shouldRejectNonPositiveQuantityOnAdd() {
        assertThatThrownBy(() -> shoppingCartService.addProductToCart(USER_A, PRODUCT_X, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("positive");

        verify(productRepository, never()).findById(any());
        verify(cartRepository, never()).save(any());
    }

    @Test
    @DisplayName("Unhappy path: sản phẩm không tồn tại khi thêm")
    void shouldRejectAddWhenProductNotFound() {
        when(productRepository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> shoppingCartService.addProductToCart(USER_A, "missing", 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not found");

        verify(cartRepository, never()).save(any());
    }

    @Test
    @DisplayName("Tồn kho giảm sau khi user khác mua: cập nhật vượt tồn mới")
    void shouldRejectUpdateWhenStockReducedByAnotherUser() {
        // User A đã có 5 trong giỏ; B mua hết phần lớn → tồn còn 4
        productX.setStockQuantity(4);
        when(productRepository.findById(PRODUCT_X)).thenReturn(Optional.of(productX));
        when(cartRepository.findByUserId(USER_A)).thenReturn(Optional.of(existingCart));

        assertThatThrownBy(() -> shoppingCartService.updateProductQuantity(USER_A, PRODUCT_X, 7))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Insufficient stock");

        assertThat(existingCart.findItem(PRODUCT_X).orElseThrow().getQuantity()).isEqualTo(5);
        verify(cartRepository, never()).save(any());
    }

    @Test
    @DisplayName("Xóa sản phẩm khỏi giỏ khi sản phẩm đã bị xóa khỏi hệ thống")
    void shouldRemoveFromCartEvenWhenProductDeletedFromCatalog() {
        when(cartRepository.findByUserId(USER_A)).thenReturn(Optional.of(existingCart));
        when(cartRepository.save(any(ShoppingCart.class))).thenAnswer(inv -> inv.getArgument(0));

        shoppingCartService.removeProductFromCart(USER_A, PRODUCT_X);

        verify(productRepository, never()).findById(any());
        assertThat(existingCart.getItems()).isEmpty();
        verify(cartRepository).save(existingCart);
    }

    @Test
    @DisplayName("Unhappy path: cập nhật sản phẩm không có trong giỏ")
    void shouldRejectUpdateWhenProductNotInCart() {
        ShoppingCart emptyItemCart = new ShoppingCart(USER_A);
        when(productRepository.findById(PRODUCT_X)).thenReturn(Optional.of(productX));
        when(cartRepository.findByUserId(USER_A)).thenReturn(Optional.of(emptyItemCart));

        assertThatThrownBy(() -> shoppingCartService.updateProductQuantity(USER_A, PRODUCT_X, 2))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not in cart");

        verify(cartRepository, never()).save(any());
    }
}
