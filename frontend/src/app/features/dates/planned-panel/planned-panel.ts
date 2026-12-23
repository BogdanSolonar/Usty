import { Component, computed, input, output } from '@angular/core';
import { DatePipe } from '@angular/common';
import { DateIdea, dateCover } from '../../../core/models/date.model';
import { planned } from '../../../core/models/user-names';
import { Calendar } from '../../../shared/calendar/calendar';

// Права колонка сторінки "Побачення":
//   - зверху календарик лише для перегляду (гортаються місяці, точки — заплановані дні)
//   - під ним — заплановані побачення рядками списку: мініатюра, назва, дата · хто запланував
@Component({
  selector: 'app-planned-panel',
  imports: [Calendar, DatePipe],
  templateUrl: './planned-panel.html',
  styleUrls: ['../../../shared/styles/list-row.css', './planned-panel.css'],
})
export class PlannedPanel {
  dates = input.required<DateIdea[]>(); // лише заплановані, впорядковані за датою
  open = output<DateIdea>();

  readonly plannedVerb = planned;
  readonly cover = dateCover;

  // { "2026-12-05": ["Пікнік на даху"] } — для точок у календарі
  marks = computed(() => {
    const marks: Record<string, string[]> = {};
    for (const d of this.dates()) {
      if (d.plannedDate) (marks[d.plannedDate] ??= []).push(d.title);
    }
    return marks;
  });
}
