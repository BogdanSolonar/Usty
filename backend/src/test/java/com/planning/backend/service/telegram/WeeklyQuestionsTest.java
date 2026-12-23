package com.planning.backend.service.telegram;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import com.planning.backend.client.TelegramClient;
import com.planning.backend.entity.BotState;
import com.planning.backend.entity.BotState.Mode;
import com.planning.backend.entity.Couple;
import com.planning.backend.entity.CoupleQuestion;
import com.planning.backend.entity.PartnerRole;
import com.planning.backend.entity.QuestionAnswer;
import com.planning.backend.entity.User;
import com.planning.backend.repository.BotStateRepository;
import com.planning.backend.repository.CoupleQuestionRepository;
import com.planning.backend.repository.CoupleRepository;
import com.planning.backend.repository.QuestionAnswerRepository;
import com.planning.backend.repository.UserRepository;

// Питання тижня: відповідь партнера видно лише після своєї
class WeeklyQuestionsTest {

    private static final long BODYA_CHAT = 111L;
    private static final long MARICHKA_CHAT = 222L;

    private final TelegramClient telegram = mock(TelegramClient.class);
    private final CoupleQuestionRepository questions = mock(CoupleQuestionRepository.class);
    private final QuestionAnswerRepository answers = mock(QuestionAnswerRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final BotStateRepository states = mock(BotStateRepository.class);
    private WeeklyQuestions weekly;

    private final Couple couple = new Couple();
    private final User bodya = new User(couple, "Бодя", "Боді", PartnerRole.HE, null, "hash");
    private final User marichka = new User(couple, "Марічка", "Марічки", PartnerRole.SHE, null, "hash");
    private CoupleQuestion question;
    private final List<QuestionAnswer> saved = new ArrayList<>();
    private BotState marichkaState;

    @BeforeEach
    void setUp() throws Exception {
        weekly = new WeeklyQuestions(telegram, new QuestionBank(), mock(CoupleRepository.class), questions, answers,
                users, states, mock(PlatformTransactionManager.class));
        ReflectionTestUtils.setField(couple, "id", 7L);
        ReflectionTestUtils.setField(bodya, "id", 1L);
        ReflectionTestUtils.setField(marichka, "id", 2L);
        bodya.linkTelegram(BODYA_CHAT, "bot");
        marichka.linkTelegram(MARICHKA_CHAT, "bot");
        question = new CoupleQuestion(couple, 1, "Що ти пам'ятаєш про наше перше побачення?", Instant.now());
        ReflectionTestUtils.setField(question, "id", 50L);
        saved.add(new QuestionAnswer(question, bodya, "Твій шарф і гарячий чай"));

        when(users.findByCouple_IdOrderByIdAsc(7L)).thenReturn(List.of(bodya, marichka));
        when(users.getReferenceById(2L)).thenReturn(marichka);
        when(questions.findFirstByCouple_IdOrderByAskedAtDesc(7L)).thenReturn(Optional.of(question));
        when(questions.findByIdAndCouple_Id(50L, 7L)).thenReturn(Optional.of(question));
        when(answers.findByQuestion_Id(50L)).thenAnswer(inv -> List.copyOf(saved));
        when(answers.save(any())).thenAnswer(inv -> {
            saved.add(inv.getArgument(0));
            return inv.getArgument(0);
        });
        marichkaState = new BotState(marichka);
        marichkaState.start(Mode.ANSWER, 50L);
        when(states.findByUser_Id(2L)).thenAnswer(inv -> Optional.ofNullable(marichkaState));
    }

    @Test
    void partnerAnswerStaysHiddenUntilYouAnswer() {
        weekly.showCurrent(marichka, MARICHKA_CHAT);

        String text = sentTo(MARICHKA_CHAT).get(0);
        assertThat(text).contains("Що ти пам'ятаєш про наше перше побачення?")
                .contains("— Ти: ще не відповідала")
                .contains("— Бодя: 🤫 відповідь відкриється, щойно відповіси ти")
                .doesNotContain("шарф");
    }

    @Test
    void answeringRevealsBothAnswersToBoth() {
        assertThat(weekly.isAnswering(marichka)).isTrue();

        weekly.onAnswer(marichka, MARICHKA_CHAT, "  Як ти нервував  ");

        assertThat(saved).extracting(QuestionAnswer::getText).containsExactly("Твій шарф і гарячий чай", "Як ти нервував");
        verify(states).delete(marichkaState);
        assertThat(sentTo(MARICHKA_CHAT)).singleElement().asString()
                .contains("Відповідь Боді:\nТвій шарф і гарячий чай");
        assertThat(sentTo(BODYA_CHAT)).singleElement().asString()
                .contains("Марічка теж відповіла").contains("Як ти нервував");
    }

    @Test
    void tooLongAnswerIsNotSaved() {
        weekly.onAnswer(marichka, MARICHKA_CHAT, "а".repeat(WeeklyQuestions.MAX_ANSWER + 1));

        verify(answers, never()).save(any());
        verify(telegram).sendMessage(eq(MARICHKA_CHAT), anyString());
    }

    @Test
    void firstAnswerOnlyTeasesThePartner() {
        saved.clear();

        weekly.onAnswer(marichka, MARICHKA_CHAT, "Твої очі");

        assertThat(sentTo(BODYA_CHAT)).singleElement().asString()
                .contains("Марічка уже відповіла").doesNotContain("Твої очі");
        verify(telegram).send(eq(MARICHKA_CHAT), org.mockito.ArgumentMatchers.contains("Щойно Бодя відповість"),
                isNull(), any());
    }

    private List<String> sentTo(long chatId) {
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(telegram, org.mockito.Mockito.atLeast(0)).sendMessage(eq(chatId), text.capture(), isNull(), any());
        return text.getAllValues();
    }

}
