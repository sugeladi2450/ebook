package com.example.bookstore.semantic;

import com.example.bookstore.repository.BookRepository;
import org.neo4j.driver.Driver;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
@ConditionalOnProperty(name="coursework.enabled", havingValue="true")
public class CatalogProjection {
    private final JdbcTemplate jdbc;
    private final Driver graph;
    private final BookRepository books;
    private final SemanticService vectors;
    private volatile boolean ready;

    public CatalogProjection(JdbcTemplate jdbc, Driver graph, BookRepository books, SemanticService vectors) {
        this.jdbc = jdbc;
        this.graph = graph;
        this.books = books;
        this.vectors = vectors;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void ready() { ready = true; }

    @Scheduled(fixedDelayString = "${projection.interval-ms:3000}")
    public void refresh() {
        if (!ready) return;
        // Seata AT branches can be locally committed before global completion.
        // Read pending changes and the undo guard from the same SQL snapshot.
        try {
            var rows = jdbc.queryForList("""
                SELECT c.item_id,c.revision,u.username,b.id AS book_id,b.title
                FROM purchase_change c
                LEFT JOIN order_item i ON i.id=c.item_id
                LEFT JOIN order_tbl o ON o.id=i.order_id AND o.status='done'
                LEFT JOIN users u ON u.id=o.user_id
                LEFT JOIN book b ON b.id=i.book_id
                WHERE NOT EXISTS (SELECT 1 FROM undo_log WHERE log_status=0)
                ORDER BY c.item_id LIMIT 100
                """);
            if (!rows.isEmpty()) {
                // Rolled-back orders no longer have a matching item.
                var valid = rows.stream().filter(r -> r.get("username") != null && r.get("book_id") != null).toList();
                writeGraph("""
                    UNWIND $rows AS row
                    MERGE (u:User {username:row.username})
                    MERGE (b:Book {bookId:row.book_id})
                    SET b.title=row.title
                    MERGE (u)-[:PURCHASED]->(b)
                    """, valid);
                jdbc.batchUpdate("DELETE FROM purchase_change WHERE item_id=? AND revision=?",
                        rows.stream().map(r -> new Object[]{r.get("item_id"),r.get("revision")}).toList());
            }
        } catch (RuntimeException e) {
            LoggerFactory.getLogger(getClass()).warn("Purchase projection pending, retrying", e);
        }
        if (!vectors.enabled()) return;
        var changes = jdbc.queryForList("""
            SELECT book_id, revision FROM catalog_change
            WHERE NOT EXISTS (SELECT 1 FROM undo_log WHERE log_status=0)
            ORDER BY changed_at LIMIT 50
            """);
        if (changes.isEmpty()) return;
        var ids = changes.stream().map(r -> ((Number)r.get("book_id")).longValue()).toList();
        var batch = books.findAllById(ids);
        var present = batch.stream().map(b -> b.getId()).collect(Collectors.toSet());
        var deleted = ids.stream().filter(id -> !present.contains(id)).toList();
        vectors.upsert(batch);
        vectors.remove(deleted);
        writeGraph("""
            UNWIND $rows AS row
            MATCH (b:Book {bookId:row.id}) SET b.title=row.title
            """, batch.stream().map(b -> Map.of("id", b.getId(), "title", b.getTitle())).toList());
        writeGraph("UNWIND $rows AS id MATCH (b:Book {bookId:id}) DETACH DELETE b", deleted);
        jdbc.batchUpdate("DELETE FROM catalog_change WHERE book_id=? AND revision=?",
                changes.stream().map(r -> new Object[]{r.get("book_id"),r.get("revision")}).toList());
    }

    private void writeGraph(String query, List<?> rows) {
        if (rows.isEmpty()) return;
        try (var session = graph.session()) {
            session.run(query, Map.of("rows", rows)).consume();
        }
    }
}
