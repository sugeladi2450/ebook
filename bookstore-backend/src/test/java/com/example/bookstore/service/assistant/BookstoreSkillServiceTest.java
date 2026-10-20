package com.example.bookstore.service.assistant;

import com.example.bookstore.entity.Book;
import com.example.bookstore.repository.BookRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
@DisplayName("书店 Function Skill")
class BookstoreSkillServiceTest {
    private static final String ISBN = "9787208194601";

    @Mock
    private BookRepository bookRepository;

    private BookstoreSkillService skillService;

    @BeforeEach
    void setUp() {
        skillService = new BookstoreSkillService(bookRepository, new ObjectMapper(), 40);
    }

    @Test
    @DisplayName("check_inventory 返回数据库中的实时库存")
    void shouldReturnInventoryByIsbn() {
        Book book = book(ISBN, 5600, 18);
        given(bookRepository.findFirstByIsbn(ISBN)).willReturn(Optional.of(book));

        ObjectNode result = skillService.check_inventory(ISBN);

        assertThat(result.path("success").asBoolean()).isTrue();
        assertThat(result.path("found").asBoolean()).isTrue();
        assertThat(result.path("stock").asInt()).isEqualTo(18);
        assertThat(result.path("available").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("错误 ISBN 返回可供模型自我纠正的结构化错误")
    void shouldReturnStructuredErrorForInvalidIsbn() {
        ObjectNode result = skillService.check_inventory("ABC-12");

        assertThat(result.path("success").asBoolean()).isFalse();
        assertThat(result.path("errorCode").asText()).isEqualTo("INVALID_ISBN");
        assertThat(result.path("message").asText()).contains("5 到 13 位数字");
    }

    @Test
    @DisplayName("get_competitor_price 返回以分为单位的模拟竞品价格")
    void shouldReturnSimulatedCompetitorPrice() {
        Book book = book(ISBN, 5600, 18);
        given(bookRepository.findFirstByIsbn(ISBN)).willReturn(Optional.of(book));

        ObjectNode result = skillService.get_competitor_price(ISBN);

        assertThat(result.path("success").asBoolean()).isTrue();
        assertThat(result.path("found").asBoolean()).isTrue();
        assertThat(result.path("price").asInt()).isPositive();
        assertThat(result.path("priceUnit").asText()).isEqualTo("cent");
        assertThat(result.path("simulated").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("ISBN 00000 可稳定复现竞争对手接口超时")
    void shouldHandleCompetitorTimeout() {
        ObjectNode result = skillService.get_competitor_price("00000");

        assertThat(result.path("success").asBoolean()).isFalse();
        assertThat(result.path("errorCode").asText()).isEqualTo("COMPETITOR_API_TIMEOUT");
        assertThat(result.path("retriable").asBoolean()).isTrue();
    }

    private Book book(String isbn, int price, int stock) {
        Book book = new Book();
        book.setId(1L);
        book.setTitle("河的第三条岸");
        book.setIsbn(isbn);
        book.setPrice(price);
        book.setStock(stock);
        return book;
    }
}
