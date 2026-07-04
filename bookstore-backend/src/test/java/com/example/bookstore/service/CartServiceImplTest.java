package com.example.bookstore.service;

import com.example.bookstore.dto.request.AddCartItemRequest;
import com.example.bookstore.dto.response.CartItemResponse;
import com.example.bookstore.entity.Book;
import com.example.bookstore.entity.CartItem;
import com.example.bookstore.entity.User;
import com.example.bookstore.repository.BookRepository;
import com.example.bookstore.repository.CartItemRepository;
import com.example.bookstore.repository.UserRepository;
import com.example.bookstore.service.impl.CartServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

/**
 * CartServiceImpl 单元测试：覆盖购物车商品添加（新加/累加）、查询和移除。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("购物车服务单元测试")
class CartServiceImplTest {

    @Mock
    private CartItemRepository cartItemRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private BookRepository bookRepository;

    @InjectMocks
    private CartServiceImpl cartService;

    private User user;
    private Book book;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setId(1L);
        user.setUsername("testuser");

        book = new Book();
        book.setId(10L);
        book.setTitle("测试图书");
        book.setPrice(2999);
        book.setStock(10);
    }

    @Nested
    @DisplayName("添加商品到购物车")
    class AddCartItem {

        @Test
        @DisplayName("首次添加：创建新购物车记录")
        void shouldCreateNewCartItem() {
            given(userRepository.findById(1L)).willReturn(Optional.of(user));
            given(bookRepository.findById(10L)).willReturn(Optional.of(book));
            given(cartItemRepository.findByUserIdAndBookId(1L, 10L)).willReturn(Optional.empty());
            given(cartItemRepository.save(any(CartItem.class))).willAnswer(inv -> {
                CartItem item = inv.getArgument(0);
                item.setId(300L);
                return item;
            });

            CartItemResponse response = cartService.addCartItem(
                    new AddCartItemRequest(1L, 10L, 3));

            assertThat(response).isNotNull();
            assertThat(response.number()).isEqualTo(3);
        }

        @Test
        @DisplayName("重复添加同一本书：数量累加而非新建")
        void shouldAccumulateQuantity() {
            CartItem existing = new CartItem();
            existing.setId(300L);
            existing.setUser(user);
            existing.setBook(book);
            existing.setNumber(2);

            given(userRepository.findById(1L)).willReturn(Optional.of(user));
            given(bookRepository.findById(10L)).willReturn(Optional.of(book));
            given(cartItemRepository.findByUserIdAndBookId(1L, 10L)).willReturn(Optional.of(existing));
            given(cartItemRepository.save(any(CartItem.class))).willAnswer(inv -> inv.getArgument(0));

            CartItemResponse response = cartService.addCartItem(
                    new AddCartItemRequest(1L, 10L, 3));

            assertThat(response.number()).isEqualTo(5); // 2 + 3
        }
    }

    @Nested
    @DisplayName("查询购物车")
    class GetCartItems {

        @Test
        @DisplayName("正常返回用户的购物车列表")
        void shouldReturnUserCartItems() {
            CartItem item = new CartItem();
            item.setId(300L);
            item.setUser(user);
            item.setBook(book);
            item.setNumber(2);

            given(userRepository.findById(1L)).willReturn(Optional.of(user));
            given(cartItemRepository.findAllByUserIdOrderByIdAsc(1L)).willReturn(List.of(item));

            List<CartItemResponse> items = cartService.getCartItems(1L);

            assertThat(items).hasSize(1);
            assertThat(items.get(0).number()).isEqualTo(2);
        }
    }

    @Nested
    @DisplayName("移除购物车商品")
    class RemoveCartItem {

        @Test
        @DisplayName("正常移除属于用户的商品")
        void shouldRemoveCartItem() {
            CartItem item = new CartItem();
            item.setId(300L);
            item.setUser(user);
            item.setBook(book);
            item.setNumber(1);

            given(userRepository.findById(1L)).willReturn(Optional.of(user));
            given(cartItemRepository.findById(300L)).willReturn(Optional.of(item));

            cartService.removeCartItem(1L, 300L);

            verify(cartItemRepository).delete(item);
        }
    }
}
