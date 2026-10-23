package com.example.bookstore.repository;

import com.example.bookstore.entity.Book;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface BookRepository extends JpaRepository<Book, Long> {

    List<Book> findAllByOrderByIdAsc();

    List<Book> findAllByTitleContainingOrderByIdAsc(String title);

    Optional<Book> findFirstByIsbn(String isbn);

    /** 按关键词模糊搜索：书名、作者、标签任一包含即返回 */
    List<Book> findByTitleContainingOrAuthorContainingOrTagContainingOrderByIdAsc(
            String title, String author, String tag);

    // ========== 分页查询方法 ==========

    /**
     * 分页查询所有图书
     */
    Page<Book> findAll(Pageable pageable);

    /**
     * 按标签（分类）分页查询
     */
    Page<Book> findByTagContaining(String tag, Pageable pageable);

    /**
     * 按关键词分页搜索（书名、作者、标签）
     */
    Page<Book> findByTitleContainingOrAuthorContainingOrTagContaining(
            String title, String author, String tag, Pageable pageable);

    // ========== 并发安全的库存扣减 ==========

    /**
     * 原子扣减库存（防止超卖）
     * WHERE 条件里加了 stock >= :number，只有库存足够时才会扣减
     * @return 受影响的行数：1 表示成功，0 表示库存不足
     */
    @Modifying
    @Query("UPDATE Book b SET b.stock = b.stock - :number WHERE b.id = :bookId AND b.stock >= :number")
    int deductStock(@Param("bookId") Long bookId, @Param("number") int number);
}
