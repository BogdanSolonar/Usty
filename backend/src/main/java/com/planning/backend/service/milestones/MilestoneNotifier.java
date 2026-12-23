package com.planning.backend.service.milestones;

import java.time.LocalDate;
import java.util.List;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.planning.backend.entity.Couple;
import com.planning.backend.repository.CoupleRepository;
import com.planning.backend.service.NotificationService;

// Привітання в Telegram у красиві дати. Перевірка кожні 10 хвилин з 9:00 до 21:59 за Києвом:
// так привітання приходить зранку, а якщо сервер саме перезапускався — трохи пізніше, але того ж дня.
// couples.milestone_notified_on не дає привітати двічі.
@Component
public class MilestoneNotifier {

    private final CoupleRepository couples;
    private final NotificationService notifications;

    public MilestoneNotifier(CoupleRepository couples, NotificationService notifications) {
        this.couples = couples;
        this.notifications = notifications;
    }

    @Scheduled(cron = "0 */10 9-21 * * *", zone = "Europe/Kyiv")
    @Transactional
    public void greet() {
        greet(LocalDate.now());
    }

    void greet(LocalDate today) {
        for (Couple couple : couples.findByTogetherSinceIsNotNull()) {
            if (today.equals(couple.getMilestoneNotifiedOn())) {
                continue;
            }
            List<Milestone> milestones = Milestones.on(couple.getTogetherSince(), today);
            if (milestones.isEmpty()) {
                continue;
            }
            notifications.send(messageText(milestones), notifications.recipients(couple.getId()));
            couple.setMilestoneNotifiedOn(today);
        }
    }

    static String messageText(List<Milestone> milestones) {
        StringBuilder text = new StringBuilder("💞 Сьогодні в нас красива дата!\n");
        for (Milestone m : milestones) {
            text.append("\n✨ ").append(m.title()).append("\n").append(m.text()).append("\n");
        }
        return text.toString().stripTrailing();
    }
}
