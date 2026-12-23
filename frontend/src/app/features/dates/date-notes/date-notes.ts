import { Component, computed, inject, input, output, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AuthService } from '../../../core/auth/auth.service';
import { DateIdea } from '../../../core/models/date.model';
import { User } from '../../../core/models/user.model';
import { DateService } from '../../../core/services/date.service';
import { UserService } from '../../../core/services/user.service';
import { UserAvatar } from '../../../shared/user-avatar/user-avatar';

// Записки до реалізованого побачення — "що сподобалося найбільше".
// Кожен пише свою; записку партнера бекенд віддає лише після того, як написав(ла) свою.
// Так обоє пишуть щиро, а Історія складається в маленький щоденник стосунків.
@Component({
  selector: 'app-date-notes',
  imports: [FormsModule, DatePipe, UserAvatar],
  templateUrl: './date-notes.html',
  styleUrl: './date-notes.css',
})
export class DateNotes {
  private dateService = inject(DateService);
  private auth = inject(AuthService);
  private userService = inject(UserService);

  date = input.required<DateIdea>();
  changed = output<DateIdea>();

  editing = signal(false);
  text = '';
  saving = signal(false);
  error = signal('');

  me = this.auth.user;
  partner = computed<User | null>(() => this.userService.users().find((u) => u.id !== this.me()?.id) ?? null);
  mine = computed(() => this.date().notes.find((n) => n.author.id === this.me()?.id) ?? null);
  theirs = computed(() => this.date().notes.find((n) => n.author.id !== this.me()?.id) ?? null);
  partnerName = computed(() => this.partner()?.name ?? 'Партнер');
  partnerWrote = computed(() => (this.partner()?.role === 'SHE' ? 'написала' : 'написав'));

  constructor() {
    if (!this.userService.users().length) this.userService.load().subscribe();
  }

  edit() {
    this.text = this.mine()?.text ?? '';
    this.editing.set(true);
  }

  save() {
    const text = this.text.trim();
    if (!text || this.saving()) return;
    this.saving.set(true);
    this.error.set('');
    this.dateService.writeNote(this.date().id, text).subscribe({
      next: (updated) => {
        this.saving.set(false);
        this.editing.set(false);
        this.changed.emit(updated);
      },
      error: () => {
        this.saving.set(false);
        this.error.set('Не вдалося зберегти записку.');
      },
    });
  }
}
