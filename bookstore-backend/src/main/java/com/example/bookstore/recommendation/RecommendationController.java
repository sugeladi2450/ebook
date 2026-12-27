package com.example.bookstore.recommendation;

import com.example.bookstore.config.JwtAuthenticationInterceptor;
import com.example.bookstore.service.auth.JwtTokenProvider.JwtUser;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/recommend/books")
public class RecommendationController {

    private final RecommendationRepository repository;

    public RecommendationController(RecommendationRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public List<BookRecommendation> recommend(
            @RequestAttribute(JwtAuthenticationInterceptor.CURRENT_USER_ATTR) JwtUser user) {
        return repository.findForUsername(user.username());
    }
}
