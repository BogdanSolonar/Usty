package com.planning.backend.service.telegram;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

// Банка питань для пари: resources/questions/couple-questions.txt — одне питання на рядок,
// рядки з "#" — заголовки розділів, порожні пропускаються. Номер питання = його місце в списку (від 1).
// Нові питання дописувати в кінець — тоді номери старих не зміняться.
@Component
public class QuestionBank {

    static final String FILE = "questions/couple-questions.txt";

    private final List<String> questions;

    public QuestionBank() throws IOException {
        try (InputStream in = new ClassPathResource(FILE).getInputStream()) {
            this.questions = parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    static List<String> parse(String content) {
        return content.lines().map(String::strip).filter(l -> !l.isEmpty() && !l.startsWith("#")).toList();
    }

    public int size() {
        return questions.size();
    }

    // number — від 1 до size()
    public String get(int number) {
        return questions.get(number - 1);
    }

    List<String> all() {
        return questions;
    }
}
