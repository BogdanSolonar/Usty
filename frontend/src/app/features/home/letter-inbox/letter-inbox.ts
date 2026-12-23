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
  output,
  signal,
  viewChild,
} from '@angular/core';
import { DatePipe } from '@angular/common';
import { OpenedLetter, SealedLetter } from '../../../core/models/letter.model';
import { LetterService } from '../../../core/services/letter.service';
import { Envelope } from '../envelope/envelope';
import { flyFrom } from '../envelope/flip';

// Капсула часу — "отримане". Під листівочкою "написати" лежить рожевий конвертик і смикається,
// щоб хотілося його відкрити. Клік — він плавно летить на середину й стає великим запечатаним
// конвертом із підписом, коли написано. Клік по конверту — печатка ламається, клапан
// відкривається і з нього виходить лист. Закрили — лист прочитано, конвертик зникає з головної.
@Component({
  selector: 'app-letter-inbox',
  imports: [Envelope, DatePipe],
  templateUrl: './letter-inbox.html',
  styleUrl: './letter-inbox.css',
})
export class LetterInbox implements OnDestroy {
  private letterService = inject(LetterService);
  private injector = inject(Injector);

  letters = input.required<SealedLetter[]>(); // що чекає на мене, найстаріший першим
  opened = output<number>(); // лист прочитано — прибрати конвертик

  private peek = viewChild<ElementRef<HTMLElement>>('peek');
  private big = viewChild<ElementRef<HTMLElement>>('big');

  next = computed(() => this.letters()[0] ?? null);
  more = computed(() => this.letters().length - 1);

  // closed — конвертик у куті; sealed — великий по центру; opening — печатка зламана, лист виходить;
  // read — лист розгорнуто
  stage = signal<'closed' | 'sealed' | 'opening' | 'read'>('closed');
  leaving = signal(false);
  current = signal<SealedLetter | null>(null);
  content = signal<OpenedLetter | null>(null);

  private timers: ReturnType<typeof setTimeout>[] = [];

  show() {
    const letter = this.next();
    const peek = this.peek()?.nativeElement;
    if (!letter || !peek || this.stage() !== 'closed') return;
    const from = peek.getBoundingClientRect();
    this.current.set(letter);
    this.content.set(null);
    this.leaving.set(false);
    this.stage.set('sealed');
    document.body.style.overflow = 'hidden';
    afterNextRender(
      () => {
        const big = this.big()?.nativeElement;
        if (big) flyFrom(from, big, 700);
      },
      { injector: this.injector },
    );
  }

  // Клік по конверту: печатка ламається, а поки клапан відкривається — бекенд віддає текст
  breakSeal() {
    const letter = this.current();
    if (!letter || this.stage() !== 'sealed') return;
    this.stage.set('opening');
    let text: OpenedLetter | null = null;
    let animated = false;
    const reveal = () => {
      if (text && animated) {
        this.content.set(text);
        this.stage.set('read');
      }
    };
    this.letterService.open(letter.id).subscribe({
      next: (opened) => {
        text = opened;
        reveal();
      },
      error: () => this.stage.set('sealed'),
    });
    this.later(() => {
      animated = true;
      reveal();
    }, 850);
  }

  close() {
    if (this.stage() === 'closed' || this.leaving()) return;
    const read = this.stage() === 'read';
    const id = this.current()?.id;
    this.leaving.set(true);
    this.later(() => {
      this.stage.set('closed');
      this.leaving.set(false);
      this.current.set(null);
      document.body.style.overflow = '';
      if (read && id != null) this.opened.emit(id);
    }, 380);
  }

  @HostListener('document:keydown.escape')
  onEscape() {
    this.close();
  }

  private later(fn: () => void, ms: number) {
    this.timers.push(setTimeout(fn, ms));
  }

  ngOnDestroy() {
    this.timers.forEach(clearTimeout);
    if (this.stage() !== 'closed') document.body.style.overflow = '';
  }
}
