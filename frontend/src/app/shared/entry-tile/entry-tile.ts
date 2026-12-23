import { Component, computed, input, linkedSignal, output } from '@angular/core';

// Медіа-плитка в мозаїці (вішліст, мрії): фото на всю площу, назва поверх фото.
// Додаткові значки передаються всередину:
//   <span tileCorner>…</span>  — правий верхній кут (маркер автора)
//   <span tileBadge>…</span>   — лівий верхній кут ("Подаровано", "Здійснилось")
// meta   — один тихий рядок під назвою (дата тощо)
// action — підпис швидкої дії при наведенні (напр. "Подаровано"); натискання — подія act
// Фото не завантажилось — спокійна світла заглушка і кнопка "Спробувати ще".
@Component({
  selector: 'app-entry-tile',
  styleUrls: ['../styles/media-tile.css', './entry-tile.css'],
  template: `
    <button class="media" [class.is-done]="done()" [class.is-broken]="broken()" type="button" (click)="open.emit()">
      @if (imageUrl() && !broken()) {
        <img
          class="media-img"
          [class.is-loaded]="loaded()"
          [src]="src()"
          [alt]="title()"
          loading="lazy"
          (load)="loaded.set(true)"
          (error)="broken.set(true)"
        />
      } @else if (broken()) {
        <span class="media-fallback">Фото не завантажилось</span>
      } @else {
        <span class="media-placeholder" aria-hidden="true">{{ emoji() }}</span>
      }
      <span class="media-caption">
        <span class="media-title">{{ title() }}</span>
        @if (meta()) {
          <span class="media-meta">{{ meta() }}</span>
        }
      </span>
    </button>
    @if (broken()) {
      <button class="btn btn-ghost btn-sm media-retry" type="button" (click)="retry()">Спробувати ще</button>
    } @else if (action()) {
      <div class="media-action">
        <button class="btn btn-primary btn-sm" type="button" (click)="act.emit()">{{ action() }}</button>
      </div>
    }
    <div class="media-corner"><ng-content select="[tileCorner]" /></div>
    <div class="media-badge"><ng-content select="[tileBadge]" /></div>
  `,
})
export class EntryTile {
  title = input.required<string>();
  imageUrl = input<string | null>(null);
  emoji = input('✨');
  done = input(false); // виконане бажання / здійснена мрія — фото в сірих тонах
  meta = input<string | null>(null);
  action = input<string | null>(null);

  open = output<void>();
  act = output<void>();

  // скидаються, щойно фото плитки змінилось
  broken = linkedSignal(() => (this.imageUrl(), false));
  loaded = linkedSignal(() => (this.imageUrl(), false));
  private attempt = linkedSignal(() => (this.imageUrl(), 0));

  // повтор — з новим параметром, щоб браузер не взяв помилку з кешу
  src = computed(() => {
    const url = this.imageUrl() ?? '';
    const n = this.attempt();
    return n ? `${url}${url.includes('?') ? '&' : '?'}retry=${n}` : url;
  });

  retry() {
    this.attempt.update((n) => n + 1);
    this.broken.set(false);
  }
}
