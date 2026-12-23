package com.planning.backend.service.telegram;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.random.RandomGenerator;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.planning.backend.client.TelegramClient;
import com.planning.backend.client.TelegramClient.Button;
import com.planning.backend.client.TelegramClient.Callback;
import com.planning.backend.entity.BotState;
import com.planning.backend.entity.BotState.Mode;
import com.planning.backend.entity.Couple;
import com.planning.backend.entity.CoupleQuestion;
import com.planning.backend.entity.QuestionAnswer;
import com.planning.backend.entity.User;
import com.planning.backend.repository.BotStateRepository;
import com.planning.backend.repository.CoupleQuestionRepository;
import com.planning.backend.repository.CoupleRepository;
import com.planning.backend.repository.QuestionAnswerRepository;
import com.planning.backend.repository.UserRepository;

// Питання тижня для пари.
//
// Раз на календарний тиждень, у випадковий момент між 10:00 і 21:00 за Києвом, бот надсилає обом
// одне питання з банки (QuestionBank) — такого, що цій парі ще не траплялося. Відповідь — кнопкою
// "Відповісти" і одним повідомленням. Відповідь партнера бот показує лише тому, хто вже відповів сам
// (таємниця на бекенді: інакше її просто не надсилаємо). З відповідей складається архів у боті.
@Service
public class WeeklyQuestions {

    private static final Logger log = LoggerFactory.getLogger(WeeklyQuestions.class);
    static final ZoneId KYIV = ZoneId.of("Europe/Kyiv");
    static final String PREFIX = "q:";
    static final int MAX_ANSWER = 2000;
    static final int ARCHIVE_PAGE = 3;
    private static final LocalTime EARLIEST = LocalTime.of(10, 0);
    private static final int WINDOW_MINUTES = 11 * 60; // до 21:00

    private final TelegramClient telegram;
    private final QuestionBank bank;
    private final CoupleRepository couples;
    private final CoupleQuestionRepository questions;
    private final QuestionAnswerRepository answers;
    private final UserRepository users;
    private final BotStateRepository states;
    private final TransactionTemplate tx;
    private final RandomGenerator random = new Random();

    public WeeklyQuestions(TelegramClient telegram, QuestionBank bank, CoupleRepository couples,
            CoupleQuestionRepository questions, QuestionAnswerRepository answers, UserRepository users,
            BotStateRepository states, PlatformTransactionManager transactions) {
        this.telegram = telegram;
        this.bank = bank;
        this.couples = couples;
        this.questions = questions;
        this.answers = answers;
        this.users = users;
        this.states = states;
        this.tx = new TransactionTemplate(transactions);
    }

    // ——— Розклад ———

    // Кожні 5 хвилин: кому вже час поставити питання
    @Scheduled(fixedDelay = 300_000, initialDelay = 60_000)
    public void tick() {
        if (!telegram.isActive()) {
            return; // без бота питання ніхто не побачить — не витрачаємо їх
        }
        Instant now = Instant.now();
        for (Long coupleId : tx.execute(s -> couples.findAll().stream().map(Couple::getId).toList())) {
            try {
                tickCouple(coupleId, now);
            } catch (RuntimeException e) {
                log.warn("Weekly question for couple {} failed: {}", coupleId, e.getMessage());
            }
        }
    }

    void tickCouple(Long coupleId, Instant now) {
        CoupleQuestion asked = tx.execute(s -> {
            Couple couple = couples.findById(coupleId).orElseThrow();
            if (couple.getNextQuestionAt() == null) {
                couple.setNextQuestionAt(firstMoment(now, random));
                return null;
            }
            if (couple.getNextQuestionAt().isAfter(now)) {
                return null;
            }
            couple.setNextQuestionAt(momentInWeek(nextMonday(now), now, random));
            if (users.findByCouple_IdOrderByIdAsc(coupleId).stream().noneMatch(u -> u.getTelegramChatId() != null)) {
                return null; // ніхто не прив'язав бота — питання прибережемо
            }
            int number = pickNumber(coupleId);
            return questions.save(new CoupleQuestion(couple, number, bank.get(number), now));
        });
        if (asked != null) {
            for (User user : users.findByCouple_IdOrderByIdAsc(coupleId)) {
                if (user.getTelegramChatId() != null) {
                    sendQuestion(user, asked, partnerOf(user).orElse(null));
                }
            }
        }
    }

    // Ще не бачене цією парою; коли банка вичерпана — те, що було найдавніше
    private int pickNumber(Long coupleId) {
        Set<Integer> asked = new HashSet<>(questions.askedNumbers(coupleId));
        List<Integer> fresh = new ArrayList<>();
        for (int n = 1; n <= bank.size(); n++) {
            if (!asked.contains(n)) {
                fresh.add(n);
            }
        }
        if (!fresh.isEmpty()) {
            return fresh.get(random.nextInt(fresh.size()));
        }
        return questions.numbersByOldestAsk(coupleId, PageRequest.of(0, 1)).get(0);
    }

    // Понеділок наступного тижня за Києвом
    static LocalDate nextMonday(Instant now) {
        return now.atZone(KYIV).toLocalDate().with(TemporalAdjusters.next(DayOfWeek.MONDAY));
    }

    // Перше питання: ще цього тижня, якщо лишився хоч один денний проміжок, інакше — наступного
    static Instant firstMoment(Instant now, RandomGenerator random) {
        LocalDate monday = now.atZone(KYIV).toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        Instant notBefore = now.plusSeconds(3600);
        ZonedDateTime lastSlot = monday.plusDays(6).atTime(EARLIEST).plusMinutes(WINDOW_MINUTES).atZone(KYIV);
        return lastSlot.toInstant().isAfter(notBefore)
                ? momentInWeek(monday, notBefore, random)
                : momentInWeek(nextMonday(now), notBefore, random);
    }

    // Випадковий момент тижня, що починається з monday, у денному проміжку 10:00–21:00 і не раніше notBefore
    static Instant momentInWeek(LocalDate monday, Instant notBefore, RandomGenerator random) {
        for (int attempt = 0; attempt < 50; attempt++) {
            Instant candidate = monday.plusDays(random.nextInt(7)).atTime(EARLIEST)
                    .plusMinutes(random.nextInt(WINDOW_MINUTES)).atZone(KYIV).toInstant();
            if (!candidate.isBefore(notBefore)) {
                return candidate;
            }
        }
        return notBefore;
    }

    // ——— Розмова ———

    private void sendQuestion(User user, CoupleQuestion q, User partner) {
        String hint = partner == null ? ""
                : "\n\nВідповідь " + partner.getNameGenitive() + " відкриється тобі, щойно відповіси ти 🤫";
        try {
            telegram.sendMessage(user.getTelegramChatId(), "❓ Питання тижня\n\n" + q.getText() + hint, null,
                    List.of(List.of(new Button("✍️ Відповісти", PREFIX + "ans:" + q.getId()))));
        } catch (RuntimeException e) {
            log.warn("Could not send weekly question to {}: {}", user.getId(), e.getMessage());
        }
    }

    // Меню "Питання тижня": поточне питання, моя відповідь і (якщо я вже відповів) — партнерова
    public void showCurrent(User me, long chatId) {
        Optional<CoupleQuestion> current = tx.execute(s -> questions.findFirstByCouple_IdOrderByAskedAtDesc(me.getCoupleId()));
        if (current.isEmpty()) {
            telegram.send(chatId, "Перше питання тижня вже в дорозі — прийде найближчими днями, "
                    + "у випадковий момент 😉", null, BotMenu.keyboard());
            return;
        }
        CoupleQuestion q = current.get();
        Answers a = answersOf(q.getId(), me);
        StringBuilder text = new StringBuilder("❓ Питання тижня\n\n").append(q.getText()).append("\n\n");
        appendAnswers(text, a, me);
        List<List<Button>> buttons = new ArrayList<>();
        if (a.mine() == null) {
            buttons.add(List.of(new Button("✍️ Відповісти", PREFIX + "ans:" + q.getId())));
        }
        buttons.add(List.of(new Button("📚 Архів", PREFIX + "arch:0")));
        sendLong(chatId, text.toString().stripTrailing(), buttons);
    }

    public boolean isAnswering(User me) {
        return states.findByUser_Id(me.getId()).map(s -> s.isActive(Mode.ANSWER, Instant.now())).orElse(false);
    }

    public void onCallback(Callback callback, User me) {
        String data = callback.data() == null ? "" : callback.data();
        telegram.answerCallback(callback.id(), null);
        long chatId = callback.chatId();
        if (data.startsWith(PREFIX + "ans:")) {
            Long id = parseLong(data.substring((PREFIX + "ans:").length()));
            startAnswer(me, chatId, id);
        } else if (data.startsWith(PREFIX + "arch:")) {
            Long page = parseLong(data.substring((PREFIX + "arch:").length()));
            archive(me, chatId, page == null ? 0 : page.intValue());
        }
    }

    private void startAnswer(User me, long chatId, Long questionId) {
        Optional<CoupleQuestion> q = questionId == null ? Optional.empty()
                : tx.execute(s -> questions.findByIdAndCouple_Id(questionId, me.getCoupleId()));
        if (q.isEmpty()) {
            telegram.sendMessage(chatId, "Цього питання вже немає.");
            return;
        }
        if (answersOf(questionId, me).mine() != null) {
            showAnswered(me, chatId, q.get());
            return;
        }
        tx.executeWithoutResult(s -> {
            BotState state = states.findByUser_Id(me.getId()).orElseGet(() -> new BotState(users.getReferenceById(me.getId())));
            state.start(Mode.ANSWER, questionId);
            states.save(state);
        });
        telegram.send(chatId, "Напиши відповідь одним повідомленням 👇\n\n" + q.get().getText(), null,
                TelegramClient.forceReply("Твоя відповідь…"));
    }

    // Текстове повідомлення, поки бот чекає відповідь
    public void onAnswer(User me, long chatId, String text) {
        String answer = text == null ? "" : text.strip();
        if (answer.isEmpty()) {
            telegram.sendMessage(chatId, "Відповідь має бути текстом — напиши її одним повідомленням.");
            return;
        }
        if (answer.codePointCount(0, answer.length()) > MAX_ANSWER) {
            telegram.sendMessage(chatId, "Задовго 🙈 Вмісти відповідь у " + MAX_ANSWER + " символів і надішли ще раз.");
            return;
        }
        Long questionId = states.findByUser_Id(me.getId()).map(BotState::getTargetId).orElseThrow();
        CoupleQuestion q = tx.execute(s -> {
            states.findByUser_Id(me.getId()).ifPresent(states::delete);
            Optional<CoupleQuestion> found = questions.findByIdAndCouple_Id(questionId, me.getCoupleId());
            if (found.isEmpty()) {
                return null;
            }
            boolean already = answers.findByQuestion_Id(questionId).stream()
                    .anyMatch(a -> a.getAuthor().getId().equals(me.getId()));
            if (!already) {
                answers.save(new QuestionAnswer(found.get(), users.getReferenceById(me.getId()), answer));
            }
            return found.get();
        });
        if (q == null) {
            telegram.send(chatId, "Цього питання вже немає.", null, BotMenu.keyboard());
            return;
        }
        Answers a = answersOf(q.getId(), me);
        Optional<User> partner = partnerOf(me);
        if (a.partner() != null && partner.isPresent()) {
            sendLong(chatId, "Записав 💞\n\n" + q.getText() + "\n\nВідповідь " + partner.get().getNameGenitive() + ":\n"
                    + a.partner(), null);
            notifyPartner(partner.get(), "💞 " + me.getName() + " теж " + BotText.verb(me, "відповів", "відповіла")
                    + " на питання тижня:\n\n" + q.getText() + "\n\n" + a.mine(), null);
        } else {
            telegram.send(chatId, "Записав 💞 Щойно " + partner.map(User::getName).orElse("партнер") + " "
                    + "відповість — покажу тобі відповідь.", null, BotMenu.keyboard());
            partner.ifPresent(p -> notifyPartner(p, "🤫 " + me.getName() + " уже " + BotText.verb(me, "відповів", "відповіла")
                    + " на питання тижня. Відповідай і ти — тоді побачиш " + BotText.verb(me, "його", "її")
                    + " відповідь.", List.of(List.of(new Button("✍️ Відповісти", PREFIX + "ans:" + q.getId())))));
        }
    }

    // Архів: свіжі зверху, по ARCHIVE_PAGE на сторінку
    public void archive(User me, long chatId, int page) {
        List<CoupleQuestion> list = tx.execute(s -> questions.findByCouple_IdOrderByAskedAtDesc(me.getCoupleId(),
                PageRequest.of(page, ARCHIVE_PAGE)));
        long total = tx.execute(s -> questions.countByCouple_Id(me.getCoupleId()));
        if (list.isEmpty()) {
            telegram.sendMessage(chatId, page == 0 ? "Архів поки порожній — перше питання ще в дорозі 😉" : "Це все 💞");
            return;
        }
        StringBuilder text = new StringBuilder(page == 0 ? "📚 Архів питань\n\n" : "");
        for (CoupleQuestion q : list) {
            text.append("❓ ").append(BotText.fullDate(q.getAskedAt().atZone(KYIV).toLocalDate())).append('\n')
                    .append(q.getText()).append("\n\n");
            appendAnswers(text, answersOf(q.getId(), me), me);
            text.append('\n');
        }
        boolean more = (long) (page + 1) * ARCHIVE_PAGE < total;
        sendLong(chatId, text.toString().stripTrailing(),
                more ? List.of(List.of(new Button("Ще", PREFIX + "arch:" + (page + 1)))) : null);
    }

    private void showAnswered(User me, long chatId, CoupleQuestion q) {
        StringBuilder text = new StringBuilder(q.getText()).append("\n\n");
        appendAnswers(text, answersOf(q.getId(), me), me);
        sendLong(chatId, text.toString().stripTrailing(), null);
    }

    // Моя відповідь і партнерова — лише якщо моя вже є
    private void appendAnswers(StringBuilder text, Answers a, User me) {
        Optional<User> partner = partnerOf(me);
        String partnerName = partner.map(User::getName).orElse("Партнер");
        text.append("— Ти: ").append(a.mine() == null ? "ще не " + BotText.verb(me, "відповідав", "відповідала") : a.mine()).append('\n');
        if (a.partner() == null) {
            text.append("— ").append(partnerName).append(": ще не ")
                    .append(partner.map(p -> BotText.verb(p, "відповідав", "відповідала")).orElse("відповідали")).append('\n');
        } else if (a.mine() == null) {
            text.append("— ").append(partnerName).append(": 🤫 відповідь відкриється, щойно відповіси ти\n");
        } else {
            text.append("— ").append(partnerName).append(": ").append(a.partner()).append('\n');
        }
    }

    // Відповіді на питання: моя і партнерова (тексти)
    record Answers(String mine, String partner) {
    }

    private Answers answersOf(Long questionId, User me) {
        return tx.execute(s -> {
            String mine = null;
            String partner = null;
            for (QuestionAnswer a : answers.findByQuestion_Id(questionId)) {
                if (a.getAuthor().getId().equals(me.getId())) {
                    mine = a.getText();
                } else {
                    partner = a.getText();
                }
            }
            return new Answers(mine, partner);
        });
    }

    private Optional<User> partnerOf(User me) {
        return users.findByCouple_IdOrderByIdAsc(me.getCoupleId()).stream()
                .filter(u -> !u.getId().equals(me.getId()))
                .findFirst();
    }

    private void notifyPartner(User partner, String text, List<List<Button>> buttons) {
        if (partner.getTelegramChatId() == null) {
            return;
        }
        try {
            for (String part : BotText.split(text)) {
                telegram.sendMessage(partner.getTelegramChatId(), part, null, buttons);
            }
        } catch (RuntimeException e) {
            log.warn("Could not notify partner {}: {}", partner.getId(), e.getMessage());
        }
    }

    // Довге повідомлення частинами; кнопки — під останньою
    private void sendLong(long chatId, String text, List<List<Button>> buttons) {
        List<String> parts = BotText.split(text);
        for (int i = 0; i < parts.size(); i++) {
            telegram.sendMessage(chatId, parts.get(i), null, i == parts.size() - 1 ? buttons : null);
        }
    }

    private static Long parseLong(String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
