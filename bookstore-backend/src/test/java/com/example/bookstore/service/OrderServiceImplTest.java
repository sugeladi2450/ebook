package com.example.bookstore.service;

import com.example.bookstore.dto.request.CheckoutRequest;
import com.example.bookstore.dto.request.DirectCheckoutRequest;
import com.example.bookstore.dto.response.OrderResponse;
import com.example.bookstore.entity.Book;
import com.example.bookstore.entity.CartItem;
import com.example.bookstore.entity.Order;
import com.example.bookstore.entity.ShippingAddress;
import com.example.bookstore.entity.User;
import com.example.bookstore.exception.EmptyCartException;
import com.example.bookstore.exception.ForbiddenOperationException;
import com.example.bookstore.exception.ResourceNotFoundException;
import com.example.bookstore.repository.BookRepository;
import com.example.bookstore.repository.CartItemRepository;
import com.example.bookstore.repository.OrderRepository;
import com.example.bookstore.repository.ShippingAddressRepository;
import com.example.bookstore.repository.UserRepository;
import com.example.bookstore.service.impl.OrderServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

/**
 * OrderServiceImpl 单元测试：覆盖购物车结算、直接购买、库存不足、空购物车等核心交易场景。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("订单服务单元测试")
class OrderServiceImplTest {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private CartItemRepository cartItemRepository;
    @Mock
    private BookRepository bookRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ShippingAddressRepository shippingAddressRepository;

    @InjectMocks
    private OrderServiceImpl orderService;

    private User user;
    private Book book;
    private ShippingAddress address;
    private CartItem cartItem;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setId(1L);
        user.setUsername("testuser");
        user.setRole("CUSTOMER");
        user.setStatus("ACTIVE");

        book = new Book();
        book.setId(10L);
        book.setTitle("测试图书");
        book.setPrice(2999); // 29.99 元（以分为单位）
        book.setStock(5);

        address = new ShippingAddress();
        address.setUser(user);
        address.setReceiver("张三");
        address.setPhone("13800138000");

        cartItem = new CartItem();
        cartItem.setId(200L);
        cartItem.setUser(user);
        cartItem.setBook(book);
        cartItem.setNumber(2);
    }

    @Nested
    @DisplayName("购物车结算")
    class Checkout {

        @Test
        @DisplayName("正常结算：生成订单、清空购物车、扣减库存")
        void shouldCreateOrderAndClearCart() {
            // given
            given(userRepository.findById(1L)).willReturn(Optional.of(user));
            given(shippingAddressRepository.findById(100L)).willReturn(Optional.of(address));
            given(cartItemRepository.findAllByUserIdOrderByIdAsc(1L)).willReturn(List.of(cartItem));
            given(bookRepository.deductStock(10L, 2)).willReturn(1);
            given(orderRepository.save(any(Order.class))).willAnswer(invocation -> invocation.getArgument(0));

            // when
            OrderResponse response = orderService.checkout(
                    new CheckoutRequest(1L, 100L, null));

            // then
            assertThat(response).isNotNull();
            assertThat(response.userId()).isEqualTo(1L);
            assertThat(response.status()).isEqualTo("done");

            // 验证库存从 5 减到 3
            verify(bookRepository).deductStock(10L, 2);

            // 验证购物车被清空
            ArgumentCaptor<List<CartItem>> deletedItems = ArgumentCaptor.forClass(List.class);
            verify(cartItemRepository).deleteAll(deletedItems.capture());
            assertThat(deletedItems.getValue()).containsExactly(cartItem);
        }

        @Test
        @DisplayName("空购物车结算应抛出异常")
        void shouldThrowWhenCartIsEmpty() {
            given(userRepository.findById(1L)).willReturn(Optional.of(user));
            given(shippingAddressRepository.findById(100L)).willReturn(Optional.of(address));
            given(cartItemRepository.findAllByUserIdOrderByIdAsc(1L)).willReturn(List.of());

            assertThatThrownBy(() -> orderService.checkout(
                    new CheckoutRequest(1L, 100L, null)))
                    .isInstanceOf(EmptyCartException.class);
        }

        @Test
        @DisplayName("库存不足时应抛出异常")
        void shouldThrowWhenStockInsufficient() {
            book.setStock(1); // 只有 1 本，但购物车要买 2 本
            given(userRepository.findById(1L)).willReturn(Optional.of(user));
            given(shippingAddressRepository.findById(100L)).willReturn(Optional.of(address));
            given(cartItemRepository.findAllByUserIdOrderByIdAsc(1L)).willReturn(List.of(cartItem));

            assertThatThrownBy(() -> orderService.checkout(
                    new CheckoutRequest(1L, 100L, null)))
                    .isInstanceOf(ForbiddenOperationException.class)
                    .hasMessageContaining("库存不足");
        }
    }

    @Nested
    @DisplayName("直接购买")
    class DirectCheckout {

        @Test
        @DisplayName("直接购买成功：跳过购物车，直接下单并扣减库存")
        void shouldCreateOrderDirectly() {
            given(userRepository.findById(1L)).willReturn(Optional.of(user));
            given(shippingAddressRepository.findById(100L)).willReturn(Optional.of(address));
            given(bookRepository.findById(10L)).willReturn(Optional.of(book));
            given(bookRepository.deductStock(10L, 1)).willReturn(1);
            given(orderRepository.save(any(Order.class))).willAnswer(invocation -> invocation.getArgument(0));

            OrderResponse response = orderService.directCheckout(
                    new DirectCheckoutRequest(1L, 100L, 10L, 1));

            assertThat(response).isNotNull();
            verify(bookRepository).deductStock(10L, 1);
        }
    }

    @Nested
    @DisplayName("管理员订单查询")
    class AdminOrders {

        @Test
        @DisplayName("管理员查询委托仓库 鉴权由拦截器负责")
        void shouldDelegateAdminQuery() {
            given(orderRepository.searchAllOrders(null,null,null)).willReturn(List.of());
            assertThat(orderService.getAdminOrders(null,null,null)).isEmpty();
            verify(orderRepository).searchAllOrders(null,null,null);
        }
    }
}
