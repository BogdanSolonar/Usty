package com.planning.backend.service.telegram;

import java.util.List;

import org.springframework.stereotype.Service;

import com.planning.backend.client.TelegramClient;
import com.planning.backend.entity.User;
import com.planning.backend.service.DateService;

// Кнопка "Ідеї побачень": лише ідеї (заплановані й реалізовані не показуємо — їх забагато для чату).
// Які саме ідеї — вирішує DateService.ideaTitlesFor (та сама таємниця, що й на сайті).
@Service
public class DatesListBot {

    private final DateService dates;
    private final TelegramClient telegram;

    public DatesListBot(DateService dates, TelegramClient telegram) {
        this.dates = dates;
        this.telegram = telegram;
    }

    public void show(User me, long chatId) {
        for (String part : BotText.split(text(dates.ideaTitlesFor(me)))) {
            telegram.send(chatId, part, null, BotMenu.keyboard());
        }
    }

    static String text(List<String> ideas) {
        if (ideas.isEmpty()) {
            return "Ідей поки немає 🙈\n\nНадішли мені фото з підписом — і додам першу.";
        }
        StringBuilder text = new StringBuilder("💡 Ідеї побачень (").append(ideas.size()).append(")\n\n");
        for (String title : ideas) {
            text.append("• ").append(title).append('\n');
        }
        return text.toString().stripTrailing();
    }
}
