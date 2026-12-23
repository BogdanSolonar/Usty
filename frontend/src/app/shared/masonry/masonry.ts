import { DestroyRef, Directive, ElementRef, afterNextRender, computed, contentChildren, inject, input, signal } from '@angular/core';
import { ImageSize } from '../../core/models/image-size.model';
import { ROW_UNIT, TilePlacement, placeTiles } from './masonry-layout';
import { MASONRY_PRESETS, MasonryCategory } from './masonry-presets';

// Мозаїка плиток з фото. Використання:
//
//   <div appMasonry="wishlist">
//     @for (item of items(); track item.id) {
//       <app-entry-tile [appMasonryTile]="item.imageUrl" [tileSize]="item.imageSize" … />
//     }
//   </div>
//
// Сітка — CSS grid з рядками по ROW_UNIT px; кожній плитці явно задано колонку й рядок
// (розраховує masonry-layout.ts), тож розкладка детермінована і без анімацій "фізики".
// Висоту плитки задає пропорція рамки (--tile-aspect): місце резервується ще до завантаження фото.

/** Плитка мозаїки: повідомляє сітці пропорцію свого фото і отримує від неї місце. */
@Directive({
  selector: '[appMasonryTile]',
  host: {
    '[style.grid-column]': 'place() ? place()!.column + " / span " + place()!.span : null',
    '[style.grid-row]': 'place() ? place()!.row + " / span " + place()!.rows : null',
    '[style.--tile-aspect]': 'place()?.ratio ?? null',
    '[style.margin-left.px]': 'place()?.bleed ? -place()!.bleed : null',
    '[style.width]': 'place()?.bleed ? "calc(100% + " + place()!.bleed + "px)" : null',
    '[style.--tile-focus]': 'place()?.focus ?? null',
    '[attr.data-variant]': 'place()?.variant ?? null',
    '[style.--tile-delay]': 'delay()',
  },
})
export class MasonryTile {
  private grid = inject(Masonry);

  /** URL фото плитки (null — фото немає). */
  url = input<string | null>(null, { alias: 'appMasonryTile' });
  /** Розміри з бекенду; null — виміряємо фото, щойно воно завантажиться. */
  tileSize = input<ImageSize | null>(null);

  private measured = signal<{ url: string; ratio: number } | null>(null);

  ratio = computed(() => {
    const size = this.tileSize();
    if (size) return size.width / size.height;
    const m = this.measured();
    return m && m.url === this.url() ? m.ratio : null;
  });

  place = computed(() => this.grid.placementOf(this));

  // поява каскадом: кожна наступна плитка трохи пізніше (не довше ~0.5 с на всю сітку)
  delay = computed(() => `${Math.min(Math.max(this.grid.indexOf(this), 0), 12) * 40}ms`);

  constructor() {
    // подія load не спливає, але проходить фазу перехоплення — так бачимо <img> усередині плитки
    const host: HTMLElement = inject(ElementRef).nativeElement;
    const onLoad = (event: Event) => {
      const img = event.target;
      const url = this.url();
      if (img instanceof HTMLImageElement && img.naturalWidth && img.naturalHeight && url && !this.tileSize()) {
        this.measured.set({ url, ratio: img.naturalWidth / img.naturalHeight });
      }
    };
    host.addEventListener('load', onLoad, true);
    inject(DestroyRef).onDestroy(() => host.removeEventListener('load', onLoad, true));
  }
}

/** Контейнер мозаїки; значення — розділ, чий пресет ритму застосувати. */
@Directive({
  selector: '[appMasonry]',
  host: {
    class: 'masonry',
    '[style.display]': '"grid"',
    '[style.grid-template-columns]': '"repeat(" + layout().columns + ", minmax(0, 1fr))"',
    '[style.grid-auto-rows.px]': 'rowUnit',
    '[style.column-gap.px]': 'preset().gap',
    '[style.row-gap.px]': '0',
    '[style.align-items]': '"start"',
  },
})
export class Masonry {
  category = input.required<MasonryCategory>({ alias: 'appMasonry' });
  readonly rowUnit = ROW_UNIT;

  private tiles = contentChildren(MasonryTile, { descendants: true });
  private width = signal(0);
  private edgeRoom = signal(0); // px від лівого краю сітки до краю екрана — місце для вильоту

  preset = computed(() => MASONRY_PRESETS[this.category()]);

  // поки сітку ще не виміряно — орієнтовно за шириною вікна
  layout = computed(() =>
    placeTiles(
      this.tiles().map((t) => t.ratio()),
      this.width() || Math.max(320, window.innerWidth - 48),
      this.preset(),
      this.edgeRoom(),
    ),
  );

  indexOf(tile: MasonryTile): number {
    return this.tiles().indexOf(tile);
  }

  placementOf(tile: MasonryTile): TilePlacement | null {
    const index = this.indexOf(tile);
    return index < 0 ? null : (this.layout().placements[index] ?? null);
  }

  constructor() {
    const host: HTMLElement = inject(ElementRef).nativeElement;
    const measure = () => {
      const width = Math.floor(host.clientWidth);
      const room = Math.max(0, Math.floor(host.getBoundingClientRect().left));
      if (width !== this.width()) this.width.set(width);
      if (room !== this.edgeRoom()) this.edgeRoom.set(room);
    };
    // ширина сітки може лишитись тією ж, а відступ зліва — змінитись (центрований контейнер),
    // тому слухаємо і саму сітку, і вікно
    const observer = new ResizeObserver(measure);
    afterNextRender(() => {
      measure();
      observer.observe(host);
      window.addEventListener('resize', measure);
    });
    inject(DestroyRef).onDestroy(() => {
      observer.disconnect();
      window.removeEventListener('resize', measure);
    });
  }
}
