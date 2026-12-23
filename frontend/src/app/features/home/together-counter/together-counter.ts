import { Component, DestroyRef, computed, inject, input, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { CoupleInfo } from '../../../core/models/couple.model';
import { daysBetween, parseIsoDate, toIsoDate } from '../../../shared/utils/dates';
import { days } from '../../../shared/utils/plural';

// Лічильник на головній великими літерами: "Разом 74 дні", з якого дня і скільки це годин.
// Під ним одразу, без жодних кліків, — сьогоднішня красива дата або лише одна найближча
// з її описом: що буде далі — інтрига, кожна наступна відкривається, коли прийде її черга.
@Component({
  selector: 'app-together-counter',
  imports: [DatePipe],
  templateUrl: './together-counter.html',
  styleUrl: './together-counter.css',
})
export class TogetherCounter {
  info = input.required<CoupleInfo>(); // togetherSince тут завжди є

  // поточний час; щохвилини оновлюється — години рахуються наживо, а опівночі змінюється й число днів
  private now = signal(new Date());

  constructor() {
    const timer = setInterval(() => this.now.set(new Date()), 60_000);
    inject(DestroyRef).onDestroy(() => clearInterval(timer));
  }

  since = computed(() => this.info().togetherSince!);
  today = computed(() => toIsoDate(this.now()));
  days = computed(() => daysBetween(this.since(), this.today()));
  dayWord = computed(() => days(this.days()));
  hours = computed(() =>
    Math.floor((this.now().getTime() - parseIsoDate(this.since()).getTime()) / 3_600_000).toLocaleString('uk-UA'),
  );

  todayMilestones = computed(() => this.info().today);
  // якщо сторінку не перезавантажували з учора, "наступна" вже могла стати сьогоднішньою
  next = computed(() => {
    const next = this.info().next;
    return next && next.date > this.today() ? next : null;
  });
  inDays = computed(() => {
    const next = this.next();
    return next ? daysBetween(this.today(), next.date) : 0;
  });
  when = computed(() => {
    const n = this.inDays();
    return n === 1 ? 'Завтра' : `Через ${n.toLocaleString('uk-UA')} ${days(n)}`;
  });
}
