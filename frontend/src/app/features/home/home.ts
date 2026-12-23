import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { CATEGORIES } from '../../core/models/category.model';
import { CoupleInfo } from '../../core/models/couple.model';
import { SealedLetter } from '../../core/models/letter.model';
import { CoupleService } from '../../core/services/couple.service';
import { LetterService } from '../../core/services/letter.service';
import { UserService } from '../../core/services/user.service';
import { UserAvatar } from '../../shared/user-avatar/user-avatar';
import { LetterCompose } from './letter-compose/letter-compose';
import { LetterInbox } from './letter-inbox/letter-inbox';
import { ProfileMenu } from './profile-menu/profile-menu';
import { TogetherCounter } from './together-counter/together-counter';

// Головний екран: зверху великими літерами "Разом N днів" і найближча красива дата,
// під ним три вузькі вертикальні панелі; справа зверху — шапка пари (я ♥ моя половинка),
// зліва зверху визирають конвертики капсули часу: "написати" і, коли прийшов, — лист мені.
// Фон сторінки (.home-backdrop) складається з тих самих трьох фото, сильно розмитих,
// тому він завжди в тон карткам — навіть якщо фото замінити.
@Component({
  selector: 'app-home',
  imports: [RouterLink, ProfileMenu, UserAvatar, TogetherCounter, LetterCompose, LetterInbox],
  templateUrl: './home.html',
  styleUrl: './home.css',
})
export class Home implements OnInit {
  private auth = inject(AuthService);
  private userService = inject(UserService);
  private coupleService = inject(CoupleService);
  private letterService = inject(LetterService);
  private destroyRef = inject(DestroyRef);

  categories = CATEGORIES;

  // друга людина з моєї пари
  partner = computed(() => this.userService.users().find((u) => u.id !== this.auth.user()?.id) ?? null);

  couple = signal<CoupleInfo | null>(null);
  letters = signal<SealedLetter[]>([]); // прийшли мені й чекають відкриття

  ngOnInit() {
    this.auth.refresh().subscribe(); // свіжі дані про себе (аватарка, права адміна)
    this.userService.load().subscribe();
    this.coupleService.mine().subscribe((info) => this.couple.set(info));
    this.loadLetters();
    // лист може "прийти", поки сторінка відкрита
    const timer = setInterval(() => this.loadLetters(), 60_000);
    this.destroyRef.onDestroy(() => clearInterval(timer));
  }

  onOpened(id: number) {
    this.letters.update((list) => list.filter((l) => l.id !== id));
  }

  private loadLetters() {
    this.letterService.waiting().subscribe((letters) => this.letters.set(letters));
  }
}
