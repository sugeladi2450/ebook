package com.example.bookstore.semantic;

import java.math.BigDecimal;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@RestController
public record SemanticController(SemanticService service) {
    @GetMapping("/api/books/semantic-search")
    public JsonNode search(@RequestParam String q, @RequestParam(defaultValue="") String category,
            @RequestParam(required=false) BigDecimal maxPrice, @RequestParam(defaultValue="3") int k) {
        if (q.isBlank() || q.length()>300 || k<1 || k>20 || !category.matches("[\\p{L}0-9 ]{0,64}")
                || maxPrice!=null && (maxPrice.signum()<0 || maxPrice.scale()>2 || maxPrice.compareTo(BigDecimal.valueOf(10000000))>0))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return service.search(q.trim(),category.trim(),maxPrice==null ? null : maxPrice.movePointRight(2).intValueExact(),k);
    }
}
