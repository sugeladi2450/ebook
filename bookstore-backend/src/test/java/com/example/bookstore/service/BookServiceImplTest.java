package com.example.bookstore.service;

import com.example.bookstore.dto.response.BookResponse;
import com.example.bookstore.entity.Book;
import com.example.bookstore.exception.ResourceNotFoundException;
import com.example.bookstore.repository.BookRepository;
import com.example.bookstore.service.impl.BookServiceImpl;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

/**
 * BookServiceImpl 单元测试：覆盖图书列表查询和单本图书详情查询。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("图书服务单元测试")
class BookServiceImplTest {

    @Mock
    private BookRepository bookRepository;

    @InjectMocks
    private BookServiceImpl bookService;

    @Nested
    @DisplayName("获取所有图书")
    class GetAllBooks {

        @Test
        @DisplayName("正常返回图书列表")
        void shouldReturnAllBooks() {
            Book book1 = new Book();
            book1.setId(1L);
            book1.setTitle("Java 编程思想");
            book1.setAuthor("Bruce Eckel");
            book1.setPrice(9900);
            book1.setStock(10);

            Book book2 = new Book();
            book2.setId(2L);
            book2.setTitle("Spring 实战");
            book2.setAuthor("Craig Walls");
            book2.setPrice(7900);
            book2.setStock(5);

            given(bookRepository.findAllByOrderByIdAsc()).willReturn(List.of(book1, book2));

            List<BookResponse> books = bookService.getAllBooks();

            assertThat(books).hasSize(2);
            assertThat(books.get(0).title()).isEqualTo("Java 编程思想");
            assertThat(books.get(1).title()).isEqualTo("Spring 实战");
        }

        @Test
        @DisplayName("空列表正常返回")
        void shouldReturnEmptyWhenNoBooks() {
            given(bookRepository.findAllByOrderByIdAsc()).willReturn(List.of());

            List<BookResponse> books = bookService.getAllBooks();

            assertThat(books).isEmpty();
        }
    }

    @Nested
    @DisplayName("获取单本图书")
    class GetBookById {

        @Test
        @DisplayName("正常返回图书详情（含封面、作者、简介、定价、库存、出版社）")
        void shouldReturnBookDetail() {
            Book book = new Book();
            book.setId(1L);
            book.setTitle("深入理解 Java 虚拟机");
            book.setAuthor("周志明");
            book.setCover("https://example.com/cover.jpg");
            book.setIsbn("978-7-111-42190-0");
            book.setIntro("这是一本关于 JVM 的经典著作");
            book.setPrice(8900);
            book.setStock(20);
            book.setPublishLine("机械工业出版社");

            given(bookRepository.findById(1L)).willReturn(Optional.of(book));

            BookResponse response = bookService.getBookById(1L);

            assertThat(response).isNotNull();
            assertThat(response.title()).isEqualTo("深入理解 Java 虚拟机");
            assertThat(response.author()).isEqualTo("周志明");
            assertThat(response.cover()).isEqualTo("https://example.com/cover.jpg");
            assertThat(response.isbn()).isEqualTo("978-7-111-42190-0");
            assertThat(response.price()).isEqualTo(8900);
            assertThat(response.stock()).isEqualTo(20);
            assertThat(response.publishLine()).isEqualTo("机械工业出版社");
        }

        @Test
        @DisplayName("图书不存在应抛出异常")
        void shouldThrowWhenBookNotFound() {
            given(bookRepository.findById(999L)).willReturn(Optional.empty());

            assertThatThrownBy(() -> bookService.getBookById(999L))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }
}
