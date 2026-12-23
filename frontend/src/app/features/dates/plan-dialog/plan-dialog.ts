import { Component, OnInit, inject, input, output, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { DateIdea } from '../../../core/models/date.model';
import { DateService } from '../../../core/services/date.service';
import { Calendar } from '../../../shared/calendar/calendar';
import { Modal } from '../../../shared/modal/modal';
import { todayIso } from '../../../shared/utils/dates';

// "Реалізувати": календарик для вибору дати + примітка + перемикач "Таємне побачення".
// Після підтвердження бекенд ставить статус PLANNED, запам'ятовує ініціатора
// і надсилає сповіщення в Telegram. Таємне партнер бачить лише як "Таємне побачення"
// з датою й підказкою (примітка), а ідея для нього лишається серед ідей.
@Component({
  selector: 'app-plan-dialog',
  imports: [Modal, Calendar, FormsModule, DatePipe],
  templateUrl: './plan-dialog.html',
  styleUrl: './plan-dialog.css',
})
export class PlanDialog implements OnInit {
  private dateService = inject(DateService);

  date = input.required<DateIdea>();
  closed = output<void>();
  planned = output<DateIdea>();

  readonly today = todayIso();
  day = signal<string | null>(null);
  note = '';
  secret = signal(false);
  saving = signal(false);
  error = signal('');

  ngOnInit() {
    // Перепланування: підставляємо поточні дату, примітку й таємність
    const d = this.date();
    if (d.plannedDate && d.plannedDate >= this.today) this.day.set(d.plannedDate);
    this.note = d.plannedNote ?? '';
    this.secret.set(d.secret);
  }

  confirm() {
    const day = this.day();
    if (!day || this.saving()) return;
    this.saving.set(true);
    this.error.set('');
    this.dateService.plan(this.date().id, day, this.note.trim(), this.secret()).subscribe({
      next: (updated) => this.planned.emit(updated),
      error: (err: HttpErrorResponse) => {
        this.saving.set(false);
        // 409 — ідею вже взяли в таємні плани; бекенд пояснює це нейтрально
        this.error.set(err.status === 409 && err.error?.message ? err.error.message : 'Не вдалося запланувати. Спробуйте ще раз.');
      },
    });
  }
}
