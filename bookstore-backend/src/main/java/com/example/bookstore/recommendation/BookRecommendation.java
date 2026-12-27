package com.example.bookstore.recommendation;

public record BookRecommendation(Long bookId, String title, long friendPurchaseCount) {}
