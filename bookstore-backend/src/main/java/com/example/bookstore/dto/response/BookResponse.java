package com.example.bookstore.dto.response;

import com.example.bookstore.entity.Book;

public record BookResponse(
        Long id,
        String title,
        String author,
        String translator,
        String isbn,
        String tag,
        String publishLine,
        String listDesc,
        String intro,
        String intro2,
        String description,
        Integer price,
        String cover,
        Integer sales,
        Integer stock
) {
    public BookResponse withStock(Integer quantity) {
        return new BookResponse(id,title,author,translator,isbn,tag,publishLine,listDesc,intro,intro2,
                description,price,cover,sales,quantity);
    }

    public static java.util.List<BookResponse> catalog(java.util.List<Book> books,
            com.example.bookstore.inventory.client.InventoryClient client) {
        if (client == null) return books.stream().map(BookResponse::from).toList();
        var quantities = client.stocks(books.stream().map(Book::getId).toList());
        return books.stream().map(b -> from(b).withStock(quantities.get(b.getId()))).toList();
    }

    public BookResponse withTitle(String snapshotTitle) {
        return new BookResponse(id,snapshotTitle,author,translator,isbn,tag,publishLine,listDesc,intro,intro2,description,price,cover,sales,stock);
    }
    public static BookResponse from(Book book) {
        return new BookResponse(
                book.getId(),
                book.getTitle(),
                book.getAuthor(),
                book.getTranslator(),
                book.getIsbn(),
                book.getTag(),
                book.getPublishLine(),
                book.getListDesc(),
                book.getIntro(),
                book.getIntro2(),
                book.getDescription(),
                book.getPrice(),
                book.getCover(),
                book.getSales(),
                book.getStock()
        );
    }
}
