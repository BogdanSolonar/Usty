package com.planning.backend.service.telegram;

import java.util.Optional;

import org.springframework.stereotype.Service;

import com.planning.backend.client.TelegramClient;
import com.planning.backend.client.TelegramClient.Callback;
import com.planning.backend.client.TelegramClient.Message;
import com.planning.backend.client.TelegramClient.Update;
import com.planning.backend.entity.User;

// Куди йде кожне оновлення від Telegram (лише особисті чати; групові бот ігнорує).
//
//   кнопка під повідомленням  -> qa: швидке додавання / ph: фото до побачення / q: питання тижня
//   /start <код>              -> InviteService (прив'язка і пароль), потім — меню
//   незнайомець               -> InviteService (підказка про запрошення)
//   кнопка меню чи команда    -> відповідна дія (BotMenu)
//   бот чекає фото            -> DatePhotoBot
//   бот чекає відповідь       -> WeeklyQuestions (текстом)
//   усе інше                  -> QuickAddService (фото з підписом -> запис у банку)
@Service
public class BotRouter {

    private final TelegramClient telegram;
    private final InviteService invites;
    private final QuickAddService quickAdd;
    private final DatePhotoBot photos;
    private final WeeklyQuestions questions;
    private final DatesListBot datesList;

    public BotRouter(TelegramClient telegram, InviteService invites, QuickAddService quickAdd, DatePhotoBot photos,
            WeeklyQuestions questions, DatesListBot datesList) {
        this.telegram = telegram;
        this.invites = invites;
        this.quickAdd = quickAdd;
        this.photos = photos;
        this.questions = questions;
        this.datesList = datesList;
    }

    public void handle(Update update) {
        if (update.callback() != null) {
            onCallback(update.callback());
            return;
        }
        Message message = update.message();
        if (message == null || message.chatId() == null || !message.privateChat()) {
            return;
        }
        long chatId = message.chatId();
        String text = message.text();
        if (text != null && text.startsWith("/start ")) {
            link(chatId, text);
            return;
        }
        Optional<User> found = quickAdd.linkedUser(chatId);
        if (found.isEmpty()) {
            telegram.sendMessage(chatId, invites.handle(chatId, text).text());
            return;
        }
        User me = found.get();
        BotMenu.Action action = message.photo() == null ? BotMenu.action(text) : null;
        if (action != null) {
            menu(action, me, chatId);
        } else if (photos.isCollecting(me)) {
            photos.onMessage(message, me);
        } else if (text != null && questions.isAnswering(me)) {
            questions.onAnswer(me, chatId, text);
        } else {
            quickAdd.onMessage(message, me);
        }
    }

    private void onCallback(Callback callback) {
        String data = callback.data() == null ? "" : callback.data();
        if (data.startsWith(QuickAddService.PREFIX)) {
            quickAdd.onChoice(callback);
            return;
        }
        Optional<User> me = callback.chatId() == null ? Optional.empty() : quickAdd.linkedUser(callback.chatId());
        if (me.isEmpty()) {
            telegram.answerCallback(callback.id(), null);
        } else if (data.startsWith(DatePhotoBot.PREFIX)) {
            photos.onCallback(callback, me.get());
        } else if (data.startsWith(WeeklyQuestions.PREFIX)) {
            questions.onCallback(callback, me.get());
        } else {
            telegram.answerCallback(callback.id(), null);
        }
    }

    // /start <код>: прив'язка Telegram і пароль; після успіху — меню
    private void link(long chatId, String text) {
        InviteService.Reply reply = invites.handle(chatId, text);
        telegram.sendMessage(chatId, reply.text());
        if (reply.deliveredUserId() != null) {
            invites.markDelivered(reply.deliveredUserId());
        }
        quickAdd.linkedUser(chatId).ifPresent(me -> menu(BotMenu.Action.MENU, me, chatId));
    }

    private void menu(BotMenu.Action action, User me, long chatId) {
        switch (action) {
            case IDEAS -> datesList.show(me, chatId);
            case QUESTION -> questions.showCurrent(me, chatId);
            case MENU -> telegram.send(chatId, greeting(me), null, BotMenu.keyboard());
        }
    }

    // Привітання: що вміє бот і як швидко додати запис
    static String greeting(User me) {
        return "Привіт, " + me.getName() + "! 💞\n\n"
                + BotMenu.IDEAS + " — список ваших ідей\n"
                + BotMenu.QUESTION + " — питання для вас двох і архів відповідей\n\n"
                + "Після «Реалізовано» на сайті я попрошу фото з побачення і додам їх у його галерею.\n\n"
                + QuickAddRules.FORMAT;
    }
}
