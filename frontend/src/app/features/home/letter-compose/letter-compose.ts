import {
  Component,
  ElementRef,
  HostListener,
  Injector,
  OnDestroy,
  afterNextRender,
  computed,
  inject,
  input,
  signal,
  viewChild,
} from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { User } from '../../../core/models/user.model';
import { LetterService } from '../../../core/services/letter.service';
import { Envelope } from '../envelope/envelope';
import { flyFrom, flyTo } from '../envelope/flip';

// Капсула часу — "написати". Листівочка визирає з лівого верхнього кута й легенько погойдується;
// при наведенні виїжджає, клапан відкривається і з'являється підказка. Клік — аркуш "вилітає"
// з конвертика на середину: текст, коли прийти, "Надіслати". Після надсилання аркуш летить
// назад у конвертик і все — переглянути чи забрати надісланий лист не можна, хай буде сюрпризом.
@Component({
  selector: 'app-letter-compose',
  imports: [Envelope],
  templateUrl: './letter-compose.html',
  styleUrl: './letter-compose.css',
})
export class LetterCompose implements OnDestroy {
  private letterService = inject(LetterService);
  private injector = inject(Injector);

  partner = input<User | null>(null);

  private peek = viewChild.required<ElementRef<HTMLElement>>('peek');
  private sheet = viewChild<ElementRef<HTMLElement>>('sheet');

  hover = signal(false); // наведено — клапан відкритий
  writing = signal(false);
  leaving = signal(false); // аркуш летить назад, фон згасає
  justSent = signal(false); // коротке "Надіслано" біля конвертика

  text = signal('');
  when = signal(defaultWhen());
  sending = signal(false);
  error = signal('');

  minWhen = computed(() => toLocalInput(new Date(Date.now() + 60_000)));
  canSend = computed(() => this.text().trim().length > 0 && !!this.when() && !this.sending());

  private sentTimer?: ReturnType<typeof setTimeout>;

  start() {
    if (this.writing()) return;
    const from = this.peek().nativeElement.getBoundingClientRect();
    this.error.set('');
    this.leaving.set(false);
    this.writing.set(true);
    document.body.style.overflow = 'hidden';
    afterNextRender(
      () => {
        const sheet = this.sheet()?.nativeElement;
        if (!sheet) return;
        flyFrom(from, sheet);
        sheet.querySelector('textarea')?.focus({ preventScroll: true });
      },
      { injector: this.injector },
    );
  }

  send() {
    if (!this.canSend()) return;
    const deliverAt = new Date(this.when());
    if (isNaN(deliverAt.getTime()) || deliverAt.getTime() < Date.now() + 60_000) {
      this.error.set('Обери час у майбутньому — хоча б за хвилину від зараз');
      return;
    }
    this.sending.set(true);
    this.error.set('');
    this.letterService.send(this.text().trim(), deliverAt.toISOString()).subscribe({
      next: () => {
        this.sending.set(false);
        this.text.set('');
        this.when.set(defaultWhen());
        this.finish(true);
      },
      error: (e: HttpErrorResponse) => {
        this.sending.set(false);
        this.error.set(e.error?.message || 'Не вдалося надіслати. Спробуй ще раз');
      },
    });
  }

  // Закрити: аркуш летить назад у конвертик (і після надсилання — теж; текст чернетки лишається)
  async finish(sent = false) {
    if (!this.writing() || this.leaving()) return;
    this.leaving.set(true);
    const sheet = this.sheet()?.nativeElement;
    if (sheet) await flyTo(this.peek().nativeElement.getBoundingClientRect(), sheet);
    this.writing.set(false);
    this.leaving.set(false);
    document.body.style.overflow = '';
    if (sent) {
      this.justSent.set(true);
      clearTimeout(this.sentTimer);
      this.sentTimer = setTimeout(() => this.justSent.set(false), 2600);
    }
  }

  @HostListener('document:keydown.escape')
  onEscape() {
    if (this.writing()) this.finish();
  }

  onText(event: Event) {
    this.text.set((event.target as HTMLTextAreaElement).value);
  }

  onWhen(event: Event) {
    this.when.set((event.target as HTMLInputElement).value);
    this.error.set('');
  }

  ngOnDestroy() {
    clearTimeout(this.sentTimer);
    if (this.writing()) document.body.style.overflow = '';
  }
}

// Значення для <input type="datetime-local">: місцевий час "2026-12-24T09:00"
function toLocalInput(d: Date): string {
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}`;
}

// За замовчуванням — завтра о 9:00
function defaultWhen(): string {
  const d = new Date();
  d.setDate(d.getDate() + 1);
  d.setHours(9, 0, 0, 0);
  return toLocalInput(d);
}
