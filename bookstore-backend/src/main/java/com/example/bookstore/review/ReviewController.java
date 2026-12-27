package com.example.bookstore.review;

import com.example.bookstore.config.JwtAuthenticationInterceptor;
import com.example.bookstore.repository.BookRepository;
import com.example.bookstore.service.auth.JwtTokenProvider.JwtUser;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoCollection;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.bson.Document;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.mongodb.client.model.Filters.*;
import static com.mongodb.client.model.Updates.push;

@RestController
@RequestMapping("/api/reviews/{bookId}")
@ConditionalOnProperty(name="coursework.enabled", havingValue="true")
public class ReviewController {
    private final MongoCollection<Document> reviews;
    private final BookRepository books;
    private final JdbcTemplate jdbc;

    public ReviewController(MongoClient mongo, BookRepository books, JdbcTemplate jdbc) {
        reviews = mongo.getDatabase("ebook_reviews").getCollection("reviews");
        this.books = books;
        this.jdbc = jdbc;
    }

    public record Review(@Min(1) @Max(5) int rating, @NotBlank @Size(max=1000) String text) {}
    public record Reply(@NotBlank @Size(max=500) String text) {}

    private void requireBook(long id) {
        if (!books.existsById(id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    @GetMapping
    public Document list(@PathVariable long bookId, @RequestParam(defaultValue="1") int page) {
        requireBook(bookId);
        if (page < 1 || page > 1000000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var stats = reviews.aggregate(List.of(
                new Document("$match", new Document("bookId",bookId)),
                Document.parse("""
                    {"$group":{"_id":null,"reviewCount":{"$sum":1},"averageRating":{"$avg":"$rating"},
                        "totalReplies":{"$sum":{"$size":"$replies"}}}}
                    """))).first();
        if (stats == null) stats = new Document("reviewCount",0).append("totalReplies",0).append("averageRating",null);
        stats.remove("_id");
        var items = reviews.find(eq("bookId", bookId))
                .sort(new Document("createdAt",-1).append("_id",1)).skip((page-1)*10).limit(10)
                .into(new ArrayList<>());
        return stats.append("items",items);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Document create(@PathVariable long bookId, @Valid @RequestBody Review input,
            @RequestAttribute(JwtAuthenticationInterceptor.CURRENT_USER_ATTR) JwtUser user) {
        requireBook(bookId);
        var bought = jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM order_item i JOIN order_tbl o ON i.order_id=o.id
                WHERE o.user_id=? AND i.book_id=? AND o.status='done')
                """, Boolean.class, user.userId(), bookId);
        var doc = new Document("_id", UUID.randomUUID().toString()).append("bookId", bookId)
                .append("reviewer",user.username()).append("verifiedPurchase",bought)
                .append("text",input.text().trim()).append("rating",input.rating())
                .append("createdAt",System.currentTimeMillis()).append("replies",List.of());
        reviews.insertOne(doc);
        return doc;
    }

    @PostMapping("/{id}/replies")
    @ResponseStatus(HttpStatus.CREATED)
    public Document reply(@PathVariable long bookId, @PathVariable String id, @Valid @RequestBody Reply input,
            @RequestAttribute(JwtAuthenticationInterceptor.CURRENT_USER_ATTR) JwtUser user) {
        requireBook(bookId);
        var reply = new Document("reviewer",user.username()).append("text",input.text().trim());
        var key = and(eq("_id",id),eq("bookId",bookId));
        var result = reviews.updateOne(and(key,exists("replies.99",false)),push("replies",reply));
        if (result.getMatchedCount()==0) {
            if (reviews.find(key).first()==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            throw new ResponseStatusException(HttpStatus.CONFLICT,"回复已达上限");
        }
        return reply;
    }
}
