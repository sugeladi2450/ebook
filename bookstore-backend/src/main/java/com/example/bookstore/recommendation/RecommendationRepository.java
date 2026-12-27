package com.example.bookstore.recommendation;

import java.util.List;
import org.springframework.data.neo4j.repository.Neo4jRepository;
import org.springframework.data.neo4j.repository.query.Query;
import org.springframework.data.repository.query.Param;

public interface RecommendationRepository extends Neo4jRepository<GraphBook, Long> {

    // A friend reached by several paths contributes only once per book.
    @Query("""
            MATCH (viewer:User {username: $username})-[:FRIEND_OF*1..2]-(friend:User)
            WHERE friend <> viewer
            MATCH (friend)-[:PURCHASED]->(book:Book)
            WHERE NOT (viewer)-[:PURCHASED]->(book)
            WITH book, count(DISTINCT friend) AS friendPurchaseCount
            RETURN book, book.bookId AS bookId, book.title AS title, friendPurchaseCount
            ORDER BY friendPurchaseCount DESC, bookId ASC
            LIMIT 12
            """)
    List<BookRecommendation> findForUsername(@Param("username") String username);
}
