import { Component, computed, input, linkedSignal, output } from '@angular/core';
import { DatePipe } from '@angular/common';
import { DateIdea, dateCover } from '../../../core/models/date.model';
import { UserAvatar } from '../../../shared/user-avatar/user-avatar';

// Медіа-плитка побачення (фото на всю площу, назва поверх фото):
//   - у правому верхньому куті — аватарка автора ідеї (без фото — літера)
//   - заплановане — значок з датою (лівий верхній кут)
//   - при наведенні з'являється кнопка "Реалізувати" (на телефоні видно завжди)
//   - у реалізованого — дата і кількість фото під назвою
//   - фото не завантажилось — спокійна заглушка і "Спробувати ще"
@Component({
  selector: 'app-date-tile',
  imports: [DatePipe, UserAvatar],
  templateUrl: './date-tile.html',
  styleUrls: ['../../../shared/styles/media-tile.css', './date-tile.css'],
})
export class DateTile {
  date = input.required<DateIdea>();

  open = output<void>();
  realize = output<void>();

  cover = computed(() => dateCover(this.date()));

  // скидаються, щойно фото плитки змінилось
  broken = linkedSignal(() => (this.cover(), false));
  loaded = linkedSignal(() => (this.cover(), false));
  private attempt = linkedSignal(() => (this.cover(), 0));

  // повтор — з новим параметром, щоб браузер не взяв помилку з кешу
  src = computed(() => {
    const url = this.cover() ?? '';
    const n = this.attempt();
    return n ? `${url}${url.includes('?') ? '&' : '?'}retry=${n}` : url;
  });

  retry() {
    this.attempt.update((n) => n + 1);
    this.broken.set(false);
  }
}
