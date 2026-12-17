package com.yzh1019.library.statistics;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.yzh1019.library.statistics.LibraryModels.*;

@RestController
@Validated
public class LibraryController {
    private final LibraryService service;

    public LibraryController(LibraryService service) {
        this.service = service;
    }

    @GetMapping("/api/statistics/meta")
    Meta meta() {
        return service.meta();
    }

    @GetMapping("/api/statistics/overview")
    Overview overview() {
        return service.overview();
    }

    @GetMapping("/api/statistics/ranking")
    Ranking ranking(@RequestParam(defaultValue = "5") @Min(1) @Max(5) int limit) {
        return service.ranking(limit);
    }

    @GetMapping("/api/statistics/categories")
    Categories categories() {
        return service.categories();
    }

    @GetMapping("/api/books")
    Books search(@RequestParam(defaultValue = "") @Size(max = 128) String q,
                 @RequestParam(defaultValue = "0") @Min(0) @Max(1000000) int page,
                 @RequestParam(defaultValue = "10") @Min(1) @Max(50) int size) {
        return service.search(q, page, size);
    }
}
