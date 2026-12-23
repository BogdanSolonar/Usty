package com.planning.backend.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.planning.backend.dto.couple.CoupleResponse;
import com.planning.backend.service.CoupleService;

// Моя пара: "наша дата" і красиві дати
@RestController
@RequestMapping("/api/couple")
public class CoupleController {

    private final CoupleService coupleService;

    public CoupleController(CoupleService coupleService) {
        this.coupleService = coupleService;
    }

    // GET /api/couple -> {togetherSince, today: [...], upcoming: [...]}
    @GetMapping
    public CoupleResponse mine() {
        return coupleService.mine();
    }
}
