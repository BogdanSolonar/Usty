package com.planning.backend.service.telegram;

import com.planning.backend.client.TelegramClient.Message;

// Правила швидкого додавання через бота (чистий розбір, без бази й мережі).
// Приймаємо рівно одне фото (не альбом і не файлом) з підписом:
//   1-й рядок — назва, до 50 символів;
//   наступні рядки — опис, за бажанням, до 1000 символів.
// Усе інше відсіюємо з коротким поясненням, що не так і як надіслати правильно.
final class QuickAddRules {

    static final int MAX_TITLE = 50;
    static final int MAX_DESCRIPTION = 1000;
    static final long MAX_PHOTO_BYTES = 10L * 1024 * 1024;

    static final String FORMAT = """
            Як швидко додати запис:
            надішли мені одне фото з підписом.

            1-й рядок підпису — назва (до 50 символів)
            наступні рядки — опис (за бажанням)

            А я спитаю, куди його додати: у побачення, вішліст чи мрії.""";

    // Або готовий запис, або пояснення, чому ні
    record Result(String title, String description, String error) {

        static Result ok(String title, String description) {
            return new Result(title, description, null);
        }

        static Result error(String error) {
            return new Result(null, null, error);
        }

        boolean valid() {
            return error == null;
        }
    }

    private QuickAddRules() {
    }

    static Result check(Message message) {
        if (message.mediaGroupId() != null) {
            return Result.error("Тут кілька фото одразу. Надішли, будь ласка, лише одне фото з підписом.\n\n" + FORMAT);
        }
        if (message.photo() == null) {
            if (message.document() != null) {
                return Result.error("Фото надіслано файлом. Надішли його як звичайне фото "
                        + "(не «як файл») і додай підпис.\n\n" + FORMAT);
            }
            return Result.error("Бракує фото.\n\n" + FORMAT);
        }
        if (message.photo().fileSize() != null && message.photo().fileSize() > MAX_PHOTO_BYTES) {
            return Result.error("Фото завелике (більше 10 МБ). Надішли менше.");
        }
        String caption = message.caption() == null ? "" : message.caption().strip();
        if (caption.isEmpty()) {
            return Result.error("Бракує підпису: перший рядок — назва запису.\n\n" + FORMAT);
        }
        String[] lines = caption.split("\\R", 2);
        String title = lines[0].strip();
        String description = lines.length > 1 ? lines[1].strip() : "";
        int titleLength = title.codePointCount(0, title.length());
        if (titleLength > MAX_TITLE) {
            return Result.error("Назва задовга: " + titleLength + " символів, а можна до " + MAX_TITLE
                    + ". Скороти перший рядок підпису й надішли фото ще раз.");
        }
        int descriptionLength = description.codePointCount(0, description.length());
        if (descriptionLength > MAX_DESCRIPTION) {
            return Result.error("Опис задовгий: " + descriptionLength + " символів, а можна до " + MAX_DESCRIPTION
                    + ". Скороти його й надішли фото ще раз.");
        }
        return Result.ok(title, description.isEmpty() ? null : description);
    }
}
