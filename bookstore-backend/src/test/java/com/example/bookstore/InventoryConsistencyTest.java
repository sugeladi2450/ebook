package com.example.bookstore;

import com.example.bookstore.book.cache.BookDetailCache;
import com.example.bookstore.dto.response.BookResponse;
import com.example.bookstore.entity.Book;
import com.example.bookstore.inventory.client.InventoryClient;
import com.example.bookstore.repository.BookRepository;
import com.example.bookstore.service.impl.BookServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InventoryConsistencyTest {
    @Test
    void listReadsOneBatchWithoutDirtyingEntities() {
        var client = mock(InventoryClient.class);
        var first = book(1L);
        var second = book(2L);
        when(client.stocks(List.of(1L, 2L))).thenReturn(Map.of(1L, 0, 2L, 26));
        var results = BookResponse.catalog(List.of(first, second), client);
        assertEquals(List.of(0, 26), results.stream().map(BookResponse::stock).toList());
        verify(client).stocks(List.of(1L, 2L));
        verifyNoMoreInteractions(client);
        assertEquals(100, first.getStock());
    }

    @Test
    void cachedDetailReflectsSaleAndDoesNotFallBackToObsoleteQuantity() {
        var service = new BookServiceImpl(mock(BookRepository.class));
        var cache = mock(BookDetailCache.class);
        var client = mock(InventoryClient.class);
        ReflectionTestUtils.setField(service, "detailCache", cache);
        ReflectionTestUtils.setField(service, "inventoryClient", client);
        when(cache.get(eq(1L), any())).thenReturn(BookResponse.from(book(1L)));
        when(client.stock(1L)).thenReturn(1, 0).thenThrow(new IllegalStateException());
        assertEquals(1, service.getBookById(1L).stock());
        assertEquals(0, service.getBookById(1L).stock());
        assertThrows(IllegalStateException.class, () -> service.getBookById(1L));
    }

    private Book book(long id) {
        Book book = new Book();
        book.setId(id);
        book.setStock(100);
        return book;
    }
}
