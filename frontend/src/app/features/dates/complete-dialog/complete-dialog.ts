import { Component, OnInit, computed, inject, input, output, signal, viewChild } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { map, of, switchMap } from 'rxjs';
import { AuthService } from '../../../core/auth/auth.service';
import { DateIdea, Place, datePlace } from '../../../core/models/date.model';
import { DateService } from '../../../core/services/date.service';
import { UserService } from '../../../core/services/user.service';
import { Calendar } from '../../../shared/calendar/calendar';
import { PlacePicker } from '../../../shared/map/place-picker';
import { Modal } from '../../../shared/modal/modal';
import { todayIso } from '../../../shared/utils/dates';
import { PhotoUploader } from '../photo-uploader/photo-uploader';

// "✓ Реалізовано": окреме вікно поверх вікна побачення.
//   1) дата (за замовчуванням — запланована, якщо вже настала)  2) місце на мапі
//   3) фото (по одному, кожне отримує оцінку)  4) записка "що сподобалося найбільше"
// "Зберегти" -> статус COMPLETED з місцем, далі фото, далі записка. Усе, крім дати, — необов'язково.
@Component({
  selector: 'app-complete-dialog',
  imports: [Modal, Calendar, DatePipe, FormsModule, PhotoUploader, PlacePicker],
  templateUrl: './complete-dialog.html',
  styleUrl: './complete-dialog.css',
})
export class CompleteDialog implements OnInit {
  private dateService = inject(DateService);
  private auth = inject(AuthService);
  private userService = inject(UserService);

  date = input.required<DateIdea>();
  closed = output<void>();
  completed = output<DateIdea>();

  readonly today = todayIso();
  day = signal<string | null>(null);
  place = signal<Place | null>(null);
  note = '';
  saving = signal(false);
  error = signal('');

  // "Марічки" — у підказці до записки
  partnerName = computed(() => {
    const partner = this.userService.users().find((u) => u.id !== this.auth.user()?.id);
    return partner ? partner.nameGenitive || partner.name : 'партнера';
  });

  private uploader = viewChild(PhotoUploader);

  ngOnInit() {
    const planned = this.date().plannedDate;
    this.day.set(planned && planned <= this.today ? planned : this.today);
    this.place.set(datePlace(this.date()));
    if (!this.userService.users().length) this.userService.load().subscribe();
  }

  close() {
    if (!this.saving()) this.closed.emit();
  }

  save() {
    const day = this.day();
    if (!day || this.saving()) return;
    const id = this.date().id;
    const uploader = this.uploader();
    const note = this.note.trim();
    this.saving.set(true);
    this.error.set('');

    // 1) статус COMPLETED + дата + місце  2) фото по одному  3) записка
    this.dateService
      .complete(id, day, this.place())
      .pipe(
        switchMap((updated) =>
          (uploader ? uploader.uploadAll(id) : of([])).pipe(
            map((photos) => ({ ...updated, photos: [...updated.photos, ...photos] })),
          ),
        ),
        switchMap((updated) =>
          note
            ? this.dateService.writeNote(id, note).pipe(map((withNote) => ({ ...withNote, photos: updated.photos })))
            : of(updated),
        ),
      )
      .subscribe({
        next: (updated) => this.completed.emit(updated),
        error: () => {
          this.saving.set(false);
          this.error.set('Не вдалося зберегти. Спробуйте ще раз.');
        },
      });
  }
}
