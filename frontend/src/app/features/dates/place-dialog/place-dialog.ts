import { Component, OnInit, inject, input, output, signal } from '@angular/core';
import { DateIdea, Place, datePlace } from '../../../core/models/date.model';
import { DateService } from '../../../core/services/date.service';
import { PlacePicker } from '../../../shared/map/place-picker';
import { Modal } from '../../../shared/modal/modal';

// "Місце на мапі" для вже реалізованого побачення (вказати пізніше або виправити)
@Component({
  selector: 'app-place-dialog',
  imports: [Modal, PlacePicker],
  template: `
    <app-modal size="narrow" (closed)="closed.emit()">
      <div class="modal-body">
        <h2 class="form-heading">Де це було?</h2>
        <p class="muted subtitle">«{{ date().title }}» — точка на мапі побачень в Історії</p>
        <app-place-picker [(place)]="place" />
        @if (error()) {
          <p class="error">{{ error() }}</p>
        }
        <div class="actions">
          <button type="button" class="btn btn-primary" [disabled]="saving()" (click)="save()">
            {{ saving() ? 'Зберігаю…' : 'Зберегти місце' }}
          </button>
        </div>
      </div>
    </app-modal>
  `,
  styles: `
    .subtitle {
      margin: -10px 0 16px;
      overflow-wrap: break-word;
    }
  `,
})
export class PlaceDialog implements OnInit {
  private dateService = inject(DateService);

  date = input.required<DateIdea>();
  closed = output<void>();
  saved = output<DateIdea>();

  place = signal<Place | null>(null);
  saving = signal(false);
  error = signal('');

  ngOnInit() {
    this.place.set(datePlace(this.date()));
  }

  save() {
    this.saving.set(true);
    this.dateService.setPlace(this.date().id, this.place()).subscribe({
      next: (updated) => this.saved.emit(updated),
      error: () => {
        this.saving.set(false);
        this.error.set('Не вдалося зберегти місце.');
      },
    });
  }
}
