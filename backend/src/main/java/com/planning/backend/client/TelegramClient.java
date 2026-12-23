package com.planning.backend.client;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.JsonNode;

// Telegram Bot API (https://api.telegram.org/bot<токен>/<метод>):
//   sendMessage         — надіслати текст у чат (пароль, сповіщення, відповіді бота; з кнопками чи меню)
//   sendPhoto           — надіслати фото з підписом ("спогад дня")
//   editMessageText     — змінити вже надіслане повідомлення (кнопки після вибору)
//   deleteMessage       — прибрати своє повідомлення (рядок стану під час завантаження фото)
//   answerCallbackQuery — відповісти на натискання кнопки (інакше на ній "крутиться" годинник)
//   getUpdates          — забрати нові повідомлення й натискання кнопок (long polling, див. TelegramPoller)
//   getFile + /file/... — завантажити фото, надіслане боту
//   setMyCommands       — команди в меню "/" біля поля вводу
//   getMe               — перевірити, що токен належить саме боту з telegram.bot-username
// Токен і ім'я бота (UstyBM_bot) лежать у backend/secrets.properties.
@Component
public class TelegramClient {

    // Більші за 10 МБ файли (як і для звичайних завантажень) не беремо
    private static final long MAX_FILE_BYTES = 10L * 1024 * 1024;

    // Нове оновлення: повідомлення в чаті або натискання кнопки під повідомленням бота
    public record Update(long updateId, Message message, Callback callback) {
    }

    // Повідомлення боту. photo — найбільший розмір надісланого фото (null — фото немає);
    // document — файл (у т.ч. фото, надіслане "як файл"); mediaGroupId != null — частина альбому
    public record Message(long messageId, Long chatId, boolean privateChat, String text, String caption,
            Photo photo, String mediaGroupId, Document document) {
    }

    public record Photo(String fileId, Long fileSize) {
    }

    public record Document(String fileId, String mimeType, Long fileSize) {
    }

    // Натискання inline-кнопки: data — те, що ми самі зашили в кнопку
    public record Callback(String id, long fromUserId, Long chatId, Long messageId, String data) {
    }

    // Кнопка під повідомленням: текст на кнопці і data, що повернеться в Callback
    public record Button(String text, String data) {
    }

    private final String botToken;
    private final boolean active;
    private final Long defaultChatId;
    private final RestClient http;
    private final String configuredUsername;
    private volatile String fetchedUsername;

    public TelegramClient(@Value("${telegram.bot-token}") String botToken,
            @Value("${telegram.chat-id}") String defaultChatId,
            @Value("${telegram.bot-username:}") String botUsername,
            @Value("${telegram.polling-enabled:true}") boolean pollingEnabled) {
        this.botToken = botToken.trim();
        this.active = pollingEnabled && !this.botToken.isEmpty();
        this.configuredUsername = botUsername.trim().replaceFirst("^@", "");
        this.defaultChatId = defaultChatId.isBlank() ? null : Long.parseLong(defaultChatId.trim());
        // long polling тримає запит до 25 с — таймаут читання має бути більшим
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(40));
        this.http = RestClient.builder().requestFactory(factory).build();
    }

    public boolean isEnabled() {
        return !botToken.isEmpty();
    }

    // Чи цей бекенд і є бот: має токен і опитує Telegram. Лише такий надсилає сповіщення, питання й спогади.
    // Локальна копія з telegram.polling-enabled=false мовчить — інакше люди отримували б дублікати
    // (і з даних локальної бази), а відповіді все одно пішли б на сервер, що опитує бота.
    public boolean isActive() {
        return active;
    }

    // Старий спільний чат із secrets.properties (telegram.chat-id) — запасний адресат для пари адміна
    public Optional<Long> defaultChatId() {
        return Optional.ofNullable(defaultChatId);
    }

    // ——— Розмітка під повідомленням ———

    // Ряди inline-кнопок під самим повідомленням
    public static Map<String, Object> inline(List<List<Button>> keyboard) {
        return Map.of("inline_keyboard", keyboard.stream()
                .map(row -> row.stream().map(b -> Map.of("text", b.text(), "callback_data", b.data())).toList())
                .toList());
    }

    // Постійне меню з кнопок замість клавіатури; натискання приходить звичайним текстом
    public static Map<String, Object> menu(List<List<String>> rows) {
        return Map.of("keyboard", rows.stream().map(row -> row.stream().map(t -> Map.of("text", t)).toList()).toList(),
                "resize_keyboard", true, "is_persistent", true);
    }

    // "Відповісти на це повідомлення": Telegram одразу відкриває поле вводу з підказкою
    public static Map<String, Object> forceReply(String placeholder) {
        return Map.of("force_reply", true, "input_field_placeholder", placeholder);
    }

    // ——— Повідомлення ———

    public void sendMessage(long chatId, String text) {
        send(chatId, text, null, null);
    }

    // Відповідь на конкретне повідомлення з рядами кнопок під нею
    public void sendMessage(long chatId, String text, Long replyTo, List<List<Button>> keyboard) {
        send(chatId, text, replyTo, keyboard == null ? null : inline(keyboard));
    }

    // Повертає id надісланого повідомлення (щоб потім змінити чи прибрати його)
    public Long send(long chatId, String text, Long replyTo, Map<String, Object> markup) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("chat_id", chatId);
        body.put("text", text);
        if (replyTo != null) {
            body.put("reply_parameters", Map.of("message_id", replyTo, "allow_sending_without_reply", true));
        }
        if (markup != null) {
            body.put("reply_markup", markup);
        }
        JsonNode result = call("sendMessage", body);
        return result != null && result.path("result").has("message_id")
                ? result.path("result").path("message_id").asLong()
                : null;
    }

    // Новий текст повідомлення бота; кнопки під ним зникають
    public void editMessageText(long chatId, long messageId, String text) {
        editMessageText(chatId, messageId, text, List.of());
    }

    // Новий текст і нові кнопки під ним
    public void editMessageText(long chatId, long messageId, String text, List<List<Button>> keyboard) {
        call("editMessageText", Map.of("chat_id", chatId, "message_id", messageId, "text", text,
                "reply_markup", inline(keyboard)));
    }

    public void deleteMessage(long chatId, long messageId) {
        call("deleteMessage", Map.of("chat_id", chatId, "message_id", messageId));
    }

    // Фото з підписом (JPEG/PNG з нашого /uploads)
    public void sendPhoto(long chatId, byte[] image, String fileName, String caption) {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("chat_id", Long.toString(chatId));
        form.add("caption", caption);
        form.add("photo", new ByteArrayResource(image) {
            @Override
            public String getFilename() {
                return fileName;
            }
        });
        http.post()
                .uri("https://api.telegram.org/bot{token}/sendPhoto", botToken)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(form)
                .retrieve()
                .toBodilessEntity();
    }

    // Коротка спливна підказка після натискання кнопки (text може бути null)
    public void answerCallback(String callbackId, String text) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("callback_query_id", callbackId);
        if (text != null) {
            body.put("text", text);
        }
        call("answerCallbackQuery", body);
    }

    // Команди в меню "/": пари (команда без "/", опис)
    public void setCommands(List<Map.Entry<String, String>> commands) {
        call("setMyCommands", Map.of("commands", commands.stream()
                .map(c -> Map.of("command", c.getKey(), "description", c.getValue())).toList()));
    }

    // Байти файлу за file_id: getFile дає шлях на серверах Telegram, далі — звичайне завантаження
    public byte[] downloadFile(String fileId) {
        JsonNode file = call("getFile", Map.of("file_id", fileId));
        JsonNode result = file == null ? null : file.path("result");
        String path = result == null ? null : result.path("file_path").asString(null);
        if (path == null || result.path("file_size").asLong(0) > MAX_FILE_BYTES) {
            throw new IllegalStateException("Telegram file is unavailable or too large");
        }
        byte[] bytes = http.get()
                .uri("https://api.telegram.org/file/bot{token}/{path}", botToken, path)
                .retrieve()
                .body(byte[].class);
        if (bytes == null || bytes.length == 0 || bytes.length > MAX_FILE_BYTES) {
            throw new IllegalStateException("Telegram file is empty or too large");
        }
        return bytes;
    }

    // Чекає до timeoutSeconds на нові оновлення; offset = id останнього обробленого + 1
    // (так Telegram розуміє, що попередні вже оброблені, і більше їх не віддає)
    public List<Update> getUpdates(long offset, int timeoutSeconds) {
        JsonNode body = http.get()
                .uri("https://api.telegram.org/bot{token}/getUpdates?offset={offset}&timeout={timeout}"
                        + "&allowed_updates={allowed}", botToken, offset, timeoutSeconds,
                        "[\"message\",\"callback_query\"]")
                .retrieve()
                .body(JsonNode.class);
        List<Update> updates = new ArrayList<>();
        if (body == null) {
            return updates;
        }
        for (JsonNode u : body.path("result")) {
            updates.add(new Update(u.path("update_id").asLong(),
                    u.has("message") ? message(u.path("message")) : null,
                    u.has("callback_query") ? callback(u.path("callback_query")) : null));
        }
        return updates;
    }

    private static Message message(JsonNode m) {
        JsonNode chat = m.path("chat");
        Photo photo = null;
        for (JsonNode size : m.path("photo")) { // розміри від меншого до більшого — беремо останній
            photo = new Photo(size.path("file_id").asString(), optionalLong(size, "file_size"));
        }
        JsonNode doc = m.path("document");
        Document document = m.has("document")
                ? new Document(doc.path("file_id").asString(), doc.path("mime_type").asString(null),
                        optionalLong(doc, "file_size"))
                : null;
        return new Message(m.path("message_id").asLong(),
                chat.has("id") ? chat.path("id").asLong() : null,
                "private".equals(chat.path("type").asString(null)),
                m.path("text").asString(null),
                m.path("caption").asString(null),
                photo,
                m.path("media_group_id").asString(null),
                document);
    }

    private static Long optionalLong(JsonNode node, String field) {
        return node.has(field) ? node.path(field).asLong() : null;
    }

    private static Callback callback(JsonNode c) {
        JsonNode msg = c.path("message");
        return new Callback(c.path("id").asString(), c.path("from").path("id").asLong(),
                msg.path("chat").has("id") ? msg.path("chat").path("id").asLong() : null,
                msg.has("message_id") ? msg.path("message_id").asLong() : null,
                c.path("data").asString(null));
    }

    private JsonNode call(String method, Map<String, Object> body) {
        return http.post()
                .uri("https://api.telegram.org/bot{token}/{method}", botToken, method)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
    }

    // Ім'я бота (без @) для посилань t.me/<ім'я>?start=<код>: з telegram.bot-username,
    // а якщо там порожньо — через getMe. null — бот не налаштований або Telegram недоступний.
    public String botUsername() {
        if (!isEnabled()) {
            return null;
        }
        return configuredUsername.isEmpty() ? actualUsername() : configuredUsername;
    }

    // Справжнє ім'я бота, якому належить токен (getMe; запитується один раз)
    public String actualUsername() {
        if (fetchedUsername == null && isEnabled()) {
            try {
                JsonNode me = http.get().uri("https://api.telegram.org/bot{token}/getMe", botToken)
                        .retrieve().body(JsonNode.class);
                String name = me == null ? null : me.path("result").path("username").asString(null);
                fetchedUsername = name == null || name.isBlank() ? null : name;
            } catch (RuntimeException e) {
                return null;
            }
        }
        return fetchedUsername;
    }
}
