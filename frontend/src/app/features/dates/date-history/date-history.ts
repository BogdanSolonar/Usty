import { Component, OnInit, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { category } from '../../../core/models/category.model';
import { DateIdea, dateCover } from '../../../core/models/date.model';
import { EntryRequest } from '../../../core/models/entry.model';
import { DateService } from '../../../core/services/date.service';
import { EntryForm } from '../../../shared/entry-form/entry-form';
import { PageHero } from '../../../shared/page-hero/page-hero';
import { DateDetails } from '../date-details/date-details';
import { DatesMap } from '../../../shared/map/dates-map';
import { UserAvatar } from '../../../shared/user-avatar/user-avatar';

// "Історія": реалізовані побачення рядками списку (мініатюра, назва, дата · кількість фото · записки),
// праворуч — мапа побачень (пін з фото на кожному позначеному місці).
// Клік — перегляд усіх фото і дозавантаження нових.
@Component({
  selector: 'app-date-history',
  imports: [PageHero, DateDetails, EntryForm, UserAvatar, DatePipe, DatesMap],
  templateUrl: './date-history.html',
  styleUrls: ['../../../shared/styles/list-row.css', '../dates-shared.css', './date-history.css'],
})
export class DateHistory implements OnInit {
  private dateService = inject(DateService);

  readonly info = category('dates');
  readonly cover = dateCover;

  dates = signal<DateIdea[]>([]);
  loaded = signal(false);
  loadError = signal(false);

  modal = signal<'none' | 'details' | 'form'>('none');
  selected = signal<DateIdea | null>(null);
  hovered = signal<number | null>(null); // рядок під мишкою — мапа показує його місце

  saveFn = (request: EntryRequest) => this.dateService.update(this.selected()!.id, request);

  ngOnInit() {
    this.dateService.history().subscribe({
      next: (dates) => {
        this.dates.set(dates);
        this.loaded.set(true);
      },
      error: () => this.loadError.set(true),
    });
  }

  openDetails(date: DateIdea) {
    this.selected.set(date);
    this.modal.set('details');
  }

  close() {
    if (this.modal() === 'form') {
      this.modal.set('details');
      return;
    }
    this.modal.set('none');
    this.selected.set(null);
  }

  onChanged(date: DateIdea) {
    this.dates.update((list) => list.map((d) => (d.id === date.id ? date : d)));
    this.selected.set(date);
  }

  onSaved(result: unknown) {
    this.onChanged(result as DateIdea);
    this.modal.set('details');
  }

  onDeleted(id: number) {
    this.dates.update((list) => list.filter((d) => d.id !== id));
    this.close();
  }
}
