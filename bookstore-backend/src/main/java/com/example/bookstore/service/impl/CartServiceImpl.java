package com.example.bookstore.service.impl;

import com.example.bookstore.dto.request.AddCartItemRequest;
import com.example.bookstore.dto.response.CartItemResponse;
import com.example.bookstore.entity.Book;
import com.example.bookstore.entity.CartItem;
import com.example.bookstore.entity.User;
import com.example.bookstore.exception.ResourceNotFoundException;
import com.example.bookstore.repository.BookRepository;
import com.example.bookstore.repository.CartItemRepository;
import com.example.bookstore.repository.UserRepository;
import com.example.bookstore.service.CartService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 购物车服务实现：管理用户购物车中的商品。
 * 添加商品时若已存在同一本书则累加数量，移除时会校验商品归属。
 */
@Service
public class CartServiceImpl implements CartService {
    private final CartItemRepository cartItemRepository;
    private final UserRepository userRepository;
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private com.example.bookstore.inventory.client.InventoryClient inventoryClient;
    private final BookRepository bookRepository;

    public CartServiceImpl(CartItemRepository cartItemRepository,
                           UserRepository userRepository,
                           BookRepository bookRepository) {
        this.cartItemRepository = cartItemRepository;
        this.userRepository = userRepository;
        this.bookRepository = bookRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<CartItemResponse> getCartItems(Long userId) {
        ensureUser(userId);
        var items = cartItemRepository.findAllByUserIdOrderByIdAsc(userId)
                .stream()
                .map(CartItemResponse::from).toList();
        if (inventoryClient == null) return items;
        var stocks = inventoryClient.stocks(items.stream().map(i -> i.book().id()).toList());
        return items.stream().map(i -> new CartItemResponse(i.id(), i.userId(),
                i.book().withStock(stocks.get(i.book().id())), i.number(), i.subtotal())).toList();
    }

    @Override
    @Transactional
    public CartItemResponse addCartItem(AddCartItemRequest request) {
        User user = ensureUser(request.userId());
        Book book = bookRepository.findById(request.bookId())
                .orElseThrow(() -> new ResourceNotFoundException("Book", request.bookId()));
        int number = request.number() == null ? 1 : request.number();

        // 查一下这个用户是否已经加过同一本书
        CartItem item = cartItemRepository.findByUserIdAndBookId(user.getId(), book.getId())
                .orElseGet(() -> {
                    // 没加过 → 新建一个
                    CartItem newItem = new CartItem();
                    newItem.setUser(user);
                    newItem.setBook(book);
                    newItem.setNumber(0);
                    return newItem;
                });
        // 数量累加（加过就是累加，没加过就是 0+number）
        item.setNumber(item.getNumber() + number);
        var result = CartItemResponse.from(cartItemRepository.save(item));
        if (inventoryClient == null) return result;
        return new CartItemResponse(result.id(), result.userId(),
                result.book().withStock(inventoryClient.stock(book.getId())), result.number(), result.subtotal());
    }

    @Override
    @Transactional
    public void removeCartItem(Long userId, Long cartItemId) {
        ensureUser(userId);
        CartItem item = cartItemRepository.findById(cartItemId)
                .orElseThrow(() -> new ResourceNotFoundException("CartItem", cartItemId));
        if (!item.getUser().getId().equals(userId)) {
            throw new ResourceNotFoundException("CartItem", cartItemId);
        }
        cartItemRepository.delete(item);
    }

    private User ensureUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));
    }
}
