package com.planning.backend.service.telegram;

import java.util.List;
import java.util.Map;

import com.planning.backend.client.TelegramClient;

// Меню бота: постійні кнопки під полем вводу і ті самі дії командами в меню "/".
// Натискання кнопки меню приходить звичайним текстом — тут ми його й розпізнаємо.
final class BotMenu {

    enum Action {
        MENU, IDEAS, QUESTION
    }

    static final String IDEAS = "💡 Ідеї побачень";
    static final String QUESTION = "❓ Питання тижня";

    // Команди в меню "/" (без косої риски) і їхні описи
    static final List<Map.Entry<String, String>> COMMANDS = List.of(
            Map.entry("ideas", "Ідеї побачень"),
            Map.entry("question", "Питання тижня"),
            Map.entry("menu", "Що вміє бот"));

    private BotMenu() {
    }

    static Map<String, Object> keyboard() {
        return TelegramClient.menu(List.of(List.of(IDEAS, QUESTION)));
    }

    // Що людина натиснула (або яку команду ввела); null — це не дія меню
    static Action action(String text) {
        if (text == null) {
            return null;
        }
        return switch (text.strip()) {
            case IDEAS, "/ideas" -> Action.IDEAS;
            case QUESTION, "/question" -> Action.QUESTION;
            case "/menu", "/start", "/help" -> Action.MENU;
            default -> null;
        };
    }
}
