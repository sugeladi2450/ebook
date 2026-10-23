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

    public AdminBookServiceImpl(BookRepository bookRepository) {
        this.bookRepository = bookRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookResponse> getBooks(String keyword) {
        List<Book> books = StringUtils.hasText(keyword)
                ? bookRepository.findAllByTitleContainingOrderByIdAsc(keyword.trim())
                : bookRepository.findAllByOrderByIdAsc();
        return books.stream().map(BookResponse::from).toList();
    }

    @Override
    @Transactional
    public BookResponse createBook(AdminBookRequest request) {
        Book book = new Book();
        applyRequest(book, request);
        return BookResponse.from(bookRepository.save(book));
    }

    @Override
    @Transactional
    public BookResponse updateBook(Long bookId, AdminBookRequest request) {
        Book book = bookRepository.findById(bookId)
                .orElseThrow(() -> new ResourceNotFoundException("Book", bookId));
        applyRequest(book, request);
        return BookResponse.from(bookRepository.save(book));
    }

    @Override
    @Transactional
    public void deleteBook(Long bookId) {
        Book book = bookRepository.findById(bookId)
                .orElseThrow(() -> new ResourceNotFoundException("Book", bookId));
        try {
            bookRepository.delete(book);
            bookRepository.flush();
        } catch (DataIntegrityViolationException exception) {
            throw new ForbiddenOperationException("图书已被购物车或订单引用，暂不能删除");
        }
    }

    @Override
    @Transactional
    public BookResponse updateStock(Long bookId, int stock) {
        Book book = bookRepository.findById(bookId)
                .orElseThrow(() -> new ResourceNotFoundException("Book", bookId));
        book.setStock(stock);
        return BookResponse.from(bookRepository.save(book));
    }

    private void applyRequest(Book book, AdminBookRequest request) {
        book.setTitle(request.title().trim());
        book.setAuthor(request.author().trim());
        book.setCover(StringUtils.hasText(request.cover()) ? request.cover().trim() : "");
        book.setIsbn(StringUtils.hasText(request.isbn()) ? request.isbn().trim() : null);

        // stock 为 null 时：新建图书默认 100，更新图书保留原库存
        if (request.stock() != null) {
            book.setStock(request.stock());
        } else if (book.getId() == null) {
            book.setStock(100);
        }

        // price 为 null 时默认 0
        book.setPrice(request.price() == null ? 0 : request.price());
        book.setTag(StringUtils.hasText(request.tag()) ? request.tag().trim() : "图书");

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
