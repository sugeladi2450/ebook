package com.example.bookstore.service.impl;

import com.example.bookstore.dto.request.AdminBookRequest;
import com.example.bookstore.dto.response.BookResponse;
import com.example.bookstore.entity.Book;
import com.example.bookstore.exception.ForbiddenOperationException;
import com.example.bookstore.exception.ResourceNotFoundException;
import com.example.bookstore.repository.BookRepository;
import com.example.bookstore.service.AdminBookService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 管理员图书管理服务实现：提供图书的 CRUD 操作。
 * 权限由 JWT 拦截器校验，不再在 Service 层校验 adminId。
 * 删除图书时若被购物车或订单引用（外键约束），则捕获异常并提示不可删除。
 */
@Service
public class AdminBookServiceImpl implements AdminBookService {

    private final BookRepository bookRepository;
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private com.example.bookstore.inventory.client.InventoryClient inventoryClient;

    public AdminBookServiceImpl(BookRepository bookRepository) {
        this.bookRepository = bookRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookResponse> getBooks(String keyword) {
        List<Book> books = StringUtils.hasText(keyword)
                ? bookRepository.findAllByTitleContainingOrderByIdAsc(keyword.trim())
                : bookRepository.findAllByOrderByIdAsc();
        return BookResponse.catalog(books, inventoryClient);
    }

    @Override
    @org.apache.seata.spring.annotation.GlobalTransactional(name="catalog-write",rollbackFor=Exception.class)
    @Transactional
    public BookResponse createBook(AdminBookRequest request) {
        Book book = new Book();
        applyRequest(book, request);
        Book saved=bookRepository.saveAndFlush(book);
        if(inventoryClient!=null) inventoryClient.setStock(saved.getId(),saved.getStock());
        return BookResponse.from(saved);
    }

    @Override
    @org.apache.seata.spring.annotation.GlobalTransactional(name="catalog-write",rollbackFor=Exception.class)
    @Transactional
    public BookResponse updateBook(Long bookId, AdminBookRequest request) {
        Book book = bookRepository.findById(bookId)
                .orElseThrow(() -> new ResourceNotFoundException("Book", bookId));
        applyRequest(book, request);
        Book saved=bookRepository.saveAndFlush(book);
        if (inventoryClient != null) {
            if (request.stock() == null) return BookResponse.from(saved).withStock(inventoryClient.stock(bookId));
            inventoryClient.setStock(saved.getId(), saved.getStock());
        }
        return BookResponse.from(saved);
    }

    @Override
    @org.apache.seata.spring.annotation.GlobalTransactional(name="catalog-write",rollbackFor=Exception.class)
    @Transactional
    public void deleteBook(Long bookId) {
        Book book = bookRepository.findById(bookId)
                .orElseThrow(() -> new ResourceNotFoundException("Book", bookId));
        try {
            bookRepository.delete(book);
            bookRepository.flush();
            if (inventoryClient != null) inventoryClient.remove(bookId);
        } catch (DataIntegrityViolationException exception) {
            throw new ForbiddenOperationException("图书已被购物车或订单引用，暂不能删除");
        }
    }

    @Override
    @org.apache.seata.spring.annotation.GlobalTransactional(name="catalog-write",rollbackFor=Exception.class)
    @Transactional
    public BookResponse updateStock(Long bookId, int stock) {
        Book book = bookRepository.findById(bookId)
                .orElseThrow(() -> new ResourceNotFoundException("Book", bookId));
        book.setStock(stock);
        Book saved=bookRepository.saveAndFlush(book);
        if(inventoryClient!=null) inventoryClient.setStock(saved.getId(),stock);
        return BookResponse.from(saved);
    }

    private void applyRequest(Book book, AdminBookRequest request) {
        // title和author是必填的，直接更新
        book.setTitle(request.title().trim());
        book.setAuthor(request.author().trim());

        // 可选字段：只更新传了的，没传的保留原值
        if (StringUtils.hasText(request.cover())) {
            book.setCover(request.cover().trim());
        }
        if (request.isbn() != null) {
            book.setIsbn(request.isbn().trim());
        }
        if (request.stock() != null) {
            book.setStock(request.stock());
        } else if (book.getId() == null) {
            // 新建图书默认库存100
            book.setStock(100);
        }
        if (request.price() != null) {
            book.setPrice(request.price());
        } else if (book.getId() == null) {
            book.setPrice(0);
        }
        if (StringUtils.hasText(request.tag())) {
            book.setTag(request.tag().trim());
        } else if (book.getId() == null) {
            // 新建图书默认分类
            book.setTag("图书");
        }
        if (StringUtils.hasText(request.description())) {
            book.setDescription(request.description().trim());
            book.setIntro(request.description().trim());
        }

        // 新建图书的简介默认值
        if (book.getId() == null) {
            if (!StringUtils.hasText(book.getListDesc())) {
                book.setListDesc("暂无简介");
            }
            if (!StringUtils.hasText(book.getIntro())) {
                book.setIntro("暂无简介");
            }
            if (!StringUtils.hasText(book.getDescription())) {
                book.setDescription("暂无简介");
            }
        }
    }
}
