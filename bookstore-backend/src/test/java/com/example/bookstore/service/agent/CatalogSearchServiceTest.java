package com.example.bookstore.service.agent;

import com.example.bookstore.entity.Book;
import com.example.bookstore.repository.BookRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class CatalogSearchServiceTest {
    @Mock
    private BookRepository bookRepository;

    @Test
    void shouldSearchRealCatalogByTopic() {
        Book microsoftBook = book(
                11L,
                "刷新：重新发现商业与未来",
                "萨提亚·纳德拉",
                "商业 / 科技",
                "微软 CEO 讲述云计算、组织文化和公司的转型",
                6900
        );
        Book novel = book(
                12L,
                "1984",
                "乔治·奥威尔",
                "文学 / 小说",
                "经典反乌托邦文学",
                2800
        );
        given(bookRepository.findByTitleContainingOrAuthorContainingOrTagContainingOrderByIdAsc("微软", "微软", "微软")).willReturn(List.of(microsoftBook));

        CatalogSearchService service = new CatalogSearchService(bookRepository);
        CatalogSearchService.CatalogSearchResult result = service.search("微软", 3);

        assertThat(result.books()).isNotEmpty();
        assertThat(result.books().get(0).title()).contains("刷新");
        assertThat(result.books().get(0).price()).isEqualTo(6900);
    }

    private Book book(
            Long id,
            String title,
            String author,
            String tag,
            String description,
            int price
    ) {
        Book book = new Book();
        book.setId(id);
        book.setTitle(title);
        book.setAuthor(author);
        book.setTag(tag);
        book.setDescription(description);
        book.setPrice(price);
        book.setStock(20);
        return book;
    }
}
