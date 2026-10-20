package com.example.bookstore.repository;

import com.example.bookstore.entity.Book;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BookRepository extends JpaRepository<Book, Long> {
    List<Book> findAllByOrderByIdAsc();

    List<Book> findAllByTitleContainingOrderByIdAsc(String title);

    Optional<Book> findFirstByIsbn(String isbn);

    /** 按关键词模糊搜索：书名、作者、标签任一包含即返回 */
    List<Book> findByTitleContainingOrAuthorContainingOrTagContainingOrderByIdAsc(
            String title, String author, String tag);
}
