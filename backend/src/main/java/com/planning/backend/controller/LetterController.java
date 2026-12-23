package com.planning.backend.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.planning.backend.dto.letter.LetterRequest;
import com.planning.backend.dto.letter.OpenedLetterResponse;
import com.planning.backend.dto.letter.SealedLetterResponse;
import com.planning.backend.service.LetterService;

import jakarta.validation.Valid;

// Капсула часу: листи партнерові в майбутнє
@RestController
@RequestMapping("/api/letters")
public class LetterController {

    private final LetterService letterService;

    public LetterController(LetterService letterService) {
        this.letterService = letterService;
    }

    // GET /api/letters -> запечатані конвертики, що вже прийшли мені (без тексту)
    @GetMapping
    public List<SealedLetterResponse> waiting() {
        return letterService.waiting();
    }

    // POST /api/letters {"text": "...", "deliverAt": "2027-02-14T07:00:00Z"} -> лист партнерові
    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void send(@Valid @RequestBody LetterRequest request) {
        letterService.send(request);
    }

    // POST /api/letters/5/open -> текст листа; лист позначається прочитаним
    @PostMapping("/{id}/open")
    public OpenedLetterResponse open(@PathVariable Long id) {
        return letterService.open(id);
    }
}
