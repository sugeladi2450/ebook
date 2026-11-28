package com.example.bookstore.service.impl;

import com.example.bookstore.dto.response.BookResponse;
import com.example.bookstore.dto.response.PageResult;
import com.example.bookstore.entity.Book;
import com.example.bookstore.exception.ResourceNotFoundException;
import com.example.bookstore.repository.BookRepository;
import com.example.bookstore.service.BookService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 图书服务实现：通过 JPA Repository 查询数据库，将实体转换为响应 DTO 返回。
 */
@Service
public class BookServiceImpl implements BookService {

    private final BookRepository bookRepository;
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private com.example.bookstore.book.cache.BookDetailCache detailCache;
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private com.example.bookstore.inventory.client.InventoryClient inventoryClient;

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
    public PageResult<BookResponse> getBooksPaged(int page, int size, String category, String keyword) {
        int safePage = Math.max(1, page);
        int safeSize = Math.max(1, Math.min(size, 100));
        Pageable pageable = PageRequest.of(safePage - 1, safeSize);

        String categoryKeyword = StringUtils.hasText(category) ? category.trim() : null;
        String searchKeyword = StringUtils.hasText(keyword) ? escapeLike(keyword.trim()) : null;

        Page<Book> result;
        if (searchKeyword != null) {
            // 按关键词搜索（书名、作者、标签）
            result = bookRepository.findByTitleContainingOrAuthorContainingOrTagContaining(
                    searchKeyword, searchKeyword, searchKeyword, pageable);
        } else if (categoryKeyword != null) {
            // 按分类（标签）过滤
            result = bookRepository.findByTagContaining(categoryKeyword, pageable);
        } else {
            // 查询所有
            result = bookRepository.findAll(pageable);
        }

        List<BookResponse> items = result.getContent().stream()
                .map(BookResponse::from)
                .toList();

        return new PageResult<>(
                items,
                result.getTotalElements(),
                result.getTotalPages(),
                safePage,
                safeSize
        );
    }

    @Override
    // 图书详情查询由 loader 定义回源过程，缓存启用时由 detailCache 决定何时调用。
    public BookResponse getBookById(Long id) {
        java.util.function.Supplier<BookResponse> loader=()->bookRepository.findById(id)
                .map(book->{
                    if(inventoryClient!=null) book.setStock(inventoryClient.stock(id));
                    return BookResponse.from(book);
                })
                .orElseThrow(() -> new ResourceNotFoundException("Book",id));
        return detailCache==null?loader.get():detailCache.get(id,loader);
    }

    /**
     * 转义 LIKE 通配符：% _ \ 三个字符前面加反斜杠
     */
    private String escapeLike(String keyword) {
        return keyword
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
