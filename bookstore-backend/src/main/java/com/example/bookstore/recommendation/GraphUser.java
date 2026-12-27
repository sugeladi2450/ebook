package com.example.bookstore.recommendation;

import java.util.List;
import org.springframework.data.neo4j.core.schema.Id;
import org.springframework.data.neo4j.core.schema.Node;
import org.springframework.data.neo4j.core.schema.Relationship;

@Node("User")
public record GraphUser(
        @Id String username,
        @Relationship(type = "FRIEND_OF") List<GraphUser> friends,
        @Relationship(type = "PURCHASED") List<GraphBook> purchases) {}
