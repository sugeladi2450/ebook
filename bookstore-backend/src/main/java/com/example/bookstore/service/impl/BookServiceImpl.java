package com.example.bookstore.service.impl;

import com.example.bookstore.dto.response.BookResponse;
import com.example.bookstore.exception.ResourceNotFoundException;
import com.example.bookstore.repository.BookRepository;
import com.example.bookstore.service.BookService;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 图书服务实现：通过 JPA Repository 查询数据库，将实体转换为响应 DTO 返回。
 */
@Service
public class BookServiceImpl implements BookService {
    private final BookRepository bookRepository;

    public BookServiceImpl(BookRepository bookRepository) {
        this.bookRepository = bookRepository;
    }

    @Override
    public List<BookResponse> getAllBooks() {
        return bookRepository.findAllByOrderByIdAsc()
                .stream()
                .map(BookResponse::from)
                .toList();
    }

    @Override
    public BookResponse getBookById(Long id) {
        return bookRepository.findById(id)
                .map(BookResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Book", id));
    }
}
