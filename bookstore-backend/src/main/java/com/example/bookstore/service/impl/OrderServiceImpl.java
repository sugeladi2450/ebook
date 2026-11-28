package com.example.bookstore.service.impl;

import com.example.bookstore.dto.request.CheckoutRequest;
import com.example.bookstore.dto.request.DirectCheckoutRequest;
import com.example.bookstore.dto.response.OrderResponse;
import com.example.bookstore.entity.Book;
import com.example.bookstore.entity.CartItem;
import com.example.bookstore.entity.Order;
import com.example.bookstore.entity.OrderItem;
import com.example.bookstore.entity.ShippingAddress;
import com.example.bookstore.entity.User;
import com.example.bookstore.exception.EmptyCartException;
import com.example.bookstore.exception.ForbiddenOperationException;
import com.example.bookstore.exception.ResourceNotFoundException;
import com.example.bookstore.repository.CartItemRepository;
import com.example.bookstore.repository.BookRepository;
import com.example.bookstore.repository.OrderRepository;
import com.example.bookstore.repository.ShippingAddressRepository;
import com.example.bookstore.repository.UserRepository;
import com.example.bookstore.service.OrderService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 订单服务实现：核心交易逻辑。
 * 购物车结算时在一个事务中完成：库存校验 → 减库存 → 生成订单 → 清空购物车，
 * 保证库存扣减与订单创建的一致性。支持时间范围和书名的组合查询过滤。
 */
@Service
public class OrderServiceImpl implements OrderService {
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.example.bookstore.inventory.client.InventoryClient inventoryClient;

    // 作业环境通过库存服务扣减库存。未启用库存客户端时走本地数据库。
    private int deductStock(Long bookId, int quantity) {
        if (inventoryClient == null) return bookRepository.deductStock(bookId, quantity);
        inventoryClient.deduct(bookId, quantity);
        return 1;
    }

    private static final String ROLE_ADMIN = "ADMIN";
    private static final String STATUS_DISABLED = "DISABLED";

    private final OrderRepository orderRepository;
    private final CartItemRepository cartItemRepository;
    private final BookRepository bookRepository;
    private final UserRepository userRepository;
    private final ShippingAddressRepository shippingAddressRepository;

    public OrderServiceImpl(OrderRepository orderRepository,
                            CartItemRepository cartItemRepository,
                            BookRepository bookRepository,
                            UserRepository userRepository,
                            ShippingAddressRepository shippingAddressRepository) {
        this.orderRepository = orderRepository;
        this.cartItemRepository = cartItemRepository;
        this.bookRepository = bookRepository;
        this.userRepository = userRepository;
        this.shippingAddressRepository = shippingAddressRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrderResponse> getOrders(Long userId, LocalDate startDate, LocalDate endDate, String bookName) {
        ensureUser(userId);
        return orderRepository.searchUserOrders(
                        userId,
                        toStartAt(startDate),
                        toEndBefore(endDate),
                        normalizeKeyword(bookName)
                )
                .stream()
                .map(OrderResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrderResponse> getAdminOrders(LocalDate startDate, LocalDate endDate, String bookName) {
        return orderRepository.searchAllOrders(
                        toStartAt(startDate),
                        toEndBefore(endDate),
                        normalizeKeyword(bookName)
                )
                .stream()
                .map(OrderResponse::from)
                .toList();
    }

    // 购物车结算加入全局事务，扣减库存后保存订单和订单明细。
    @Override
    @org.apache.seata.spring.annotation.GlobalTransactional(name="ebook-checkout", rollbackFor=Exception.class)
    @Transactional
    public OrderResponse checkout(CheckoutRequest request) {
        User user = ensureUser(request.userId());
        ShippingAddress shippingAddress = ensureShippingAddress(user.getId(), request.shippingAddressId());
        List<CartItem> cartItems = getCheckoutCartItems(user.getId(), request.cartItemIds());
        if (cartItems.isEmpty()) {
            throw new EmptyCartException();
        }

        Order order = new Order();
        order.setUser(user);
        order.setUserNickname(user.getNickname());
        order.setShippingAddress(shippingAddress);
        order.setCreatedAt(LocalDateTime.now());
        order.setStatus("done");

        long amount = 0L;
        for (CartItem cartItem : cartItems) {
            int number = cartItem.getNumber() == null ? 1 : cartItem.getNumber();
            int price = cartItem.getBook().getPrice() == null ? 0 : cartItem.getBook().getPrice();

            // 原子扣减库存（防止超卖）：WHERE stock >= number，只有库存足够时才扣减
            int affectedRows = deductStock(cartItem.getBook().getId(), number);
            if (affectedRows == 0) {
                throw new ForbiddenOperationException("《" + cartItem.getBook().getTitle() + "》库存不足");
            }

            amount += (long) price * number;

            OrderItem orderItem = new OrderItem();
            orderItem.setBook(cartItem.getBook());
            orderItem.setBookTitle(cartItem.getBook().getTitle());
            orderItem.setNumber(number);
            orderItem.setPrice(price);
            order.addItem(orderItem);
        }
        order.setAmount(amount);

        Order savedOrder = orderRepository.save(order);
        cartItemRepository.deleteAll(cartItems);
        return OrderResponse.from(savedOrder);
    }

    @Override
    @org.apache.seata.spring.annotation.GlobalTransactional(name="ebook-checkout", rollbackFor=Exception.class)
    @Transactional
    public OrderResponse directCheckout(DirectCheckoutRequest request) {
        User user = ensureUser(request.userId());
        ShippingAddress shippingAddress = ensureShippingAddress(user.getId(), request.shippingAddressId());
        Book book = bookRepository.findById(request.bookId())
                .orElseThrow(() -> new ResourceNotFoundException("Book", request.bookId()));
        int number = request.number() == null ? 1 : request.number();
        int price = book.getPrice() == null ? 0 : book.getPrice();

        // 原子扣减库存（防止超卖）：WHERE stock >= number，只有库存足够时才扣减
        int affectedRows = deductStock(book.getId(), number);
        if (affectedRows == 0) {
            throw new ForbiddenOperationException("《" + book.getTitle() + "》库存不足");
        }

        Order order = new Order();
        order.setUser(user);
        order.setUserNickname(user.getNickname());
        order.setShippingAddress(shippingAddress);
        order.setCreatedAt(LocalDateTime.now());
        order.setStatus("done");
        order.setAmount((long) price * number);

        OrderItem orderItem = new OrderItem();
        orderItem.setBook(book);
        orderItem.setBookTitle(book.getTitle());
        orderItem.setNumber(number);
        orderItem.setPrice(price);
        order.addItem(orderItem);

        return OrderResponse.from(orderRepository.save(order));
    }

    private List<CartItem> getCheckoutCartItems(Long userId, List<Long> cartItemIds) {
        if (cartItemIds == null) {
            return cartItemRepository.findAllByUserIdOrderByIdAsc(userId);
        }
        if (cartItemIds.isEmpty()) {
            return List.of();
        }

        Set<Long> uniqueIds = new HashSet<>(cartItemIds);
        List<CartItem> cartItems = cartItemRepository.findAllByUserIdAndIdInOrderByIdAsc(userId, cartItemIds);
        if (cartItems.size() != uniqueIds.size()) {
            Long missingId = uniqueIds.stream()
                    .filter(id -> cartItems.stream().noneMatch(item -> item.getId().equals(id)))
                    .findFirst()
                    .orElse(null);
            throw new ResourceNotFoundException("CartItem", missingId);
        }
        return cartItems;
    }

    private User ensureUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));
    }

    private ShippingAddress ensureShippingAddress(Long userId, Long shippingAddressId) {
        ShippingAddress address = shippingAddressRepository.findById(shippingAddressId)
                .orElseThrow(() -> new ResourceNotFoundException("ShippingAddress", shippingAddressId));
        if (!address.getUser().getId().equals(userId)) {
            throw new ForbiddenOperationException("收货地址不属于当前用户");
        }
        return address;
    }

    private void ensureAdmin(Long adminId) {
        User admin = ensureUser(adminId);
        if (!ROLE_ADMIN.equals(admin.getRole())) {
            throw new ForbiddenOperationException("只有管理员可以执行该操作");
        }
        if (STATUS_DISABLED.equals(admin.getStatus())) {
            throw new ForbiddenOperationException("管理员账号已被禁用");
        }
    }

    private LocalDateTime toStartAt(LocalDate startDate) {
        return startDate == null ? null : startDate.atStartOfDay();
    }

    private LocalDateTime toEndBefore(LocalDate endDate) {
        return endDate == null ? null : endDate.plusDays(1).atStartOfDay();
    }

    private String normalizeKeyword(String keyword) {
        return StringUtils.hasText(keyword) ? keyword.trim() : null;
    }
}
