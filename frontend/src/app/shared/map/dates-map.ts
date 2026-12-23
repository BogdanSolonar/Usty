import {
  Component,
  DestroyRef,
  ElementRef,
  ViewEncapsulation,
  afterNextRender,
  computed,
  effect,
  inject,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';
import type * as Leaflet from 'leaflet';
import { DateIdea, dateCover, datePlace } from '../../core/models/date.model';
import { DEFAULT_CENTER, DEFAULT_ZOOM, addTiles, loadLeaflet, pinIcon } from './leaflet';

// Мапа побачень в Історії: на кожному місці — пін з фото побачення.
// Клік по піну — підказка з назвою й датою, клік по підказці відкриває побачення.
// focus — побачення, на яке зараз наведено в списку: мапа плавно перелітає до його місця й
// підсвічує пін; null — знову видно всі побачення.
@Component({
  selector: 'app-dates-map',
  encapsulation: ViewEncapsulation.None,
  styleUrl: './map.css',
  template: `
    <div class="usty-map dates-map" #mapEl></div>
    @if (placed().length === 0) {
      <p class="dates-map-empty">Позначайте місце, коли натискаєте «Реалізовано», — і тут з'явиться мапа ваших побачень.</p>
    } @else {
      <p class="dates-map-count">{{ placed().length }} з {{ dates().length }} побачень на мапі</p>
    }
  `,
  host: { class: 'app-dates-map' },
})
export class DatesMap {
  dates = input.required<DateIdea[]>();
  focus = input<number | null>(null);
  open = output<DateIdea>();

  placed = computed(() => this.dates().filter((d) => datePlace(d)));

  private mapEl = viewChild.required<ElementRef<HTMLElement>>('mapEl');
  private L = signal<typeof Leaflet | null>(null);
  private map?: Leaflet.Map;
  private layer?: Leaflet.LayerGroup;
  private markers = new Map<number, Leaflet.Marker>();
  private overview: [number, number][] = [];
  private focusTimer?: ReturnType<typeof setTimeout>;
  private focused: number | null = null;

  constructor() {
    const destroyRef = inject(DestroyRef);
    afterNextRender(async () => {
      const L = await loadLeaflet();
      this.map = L.map(this.mapEl().nativeElement).setView(DEFAULT_CENTER, DEFAULT_ZOOM);
      addTiles(L, this.map);
      this.layer = L.layerGroup().addTo(this.map);
      this.L.set(L);
    });
    // пін для кожного побачення з місцем; мапа показує їх усі
    effect(() => {
      const L = this.L();
      const dates = this.placed();
      if (!L || !this.map || !this.layer) return;
      this.layer.clearLayers();
      this.markers.clear();
      const points: [number, number][] = [];
      for (const d of dates) {
        const p = datePlace(d)!;
        points.push([p.latitude, p.longitude]);
        const marker = L.marker([p.latitude, p.longitude], { icon: pinIcon(L, dateCover(d)), title: d.title })
          .bindPopup(() => this.popup(d))
          .addTo(this.layer);
        this.markers.set(d.id, marker);
      }
      this.overview = points;
      this.showAll(false);
    });
    // наведення в списку: невелика затримка, щоб мапа не смикалась, коли мишку просто ведуть по рядках
    effect(() => {
      const id = this.focus();
      if (!this.L()) return;
      clearTimeout(this.focusTimer);
      this.focusTimer = setTimeout(() => this.fly(id), id == null ? 400 : 140);
    });
    destroyRef.onDestroy(() => {
      clearTimeout(this.focusTimer);
      this.map?.remove();
    });
  }

  private fly(id: number | null) {
    if (!this.map || id === this.focused) return;
    this.focused = id;
    this.markers.forEach((m, markerId) => {
      m.getElement()?.classList.toggle('focused', markerId === id);
      m.setZIndexOffset(markerId === id ? 1000 : 0);
    });
    const marker = id == null ? undefined : this.markers.get(id);
    if (marker) {
      this.map.flyTo(marker.getLatLng(), Math.max(this.map.getZoom(), 14), { duration: 0.8 });
    } else if (id == null) {
      this.showAll(true);
    }
  }

  // Усі побачення в кадрі: одне — масштаб міста, кілька — так, щоб влізли всі
  private showAll(animate: boolean) {
    const points = this.overview;
    if (!this.map || !points.length) return;
    if (points.length === 1) this.map.flyTo(points[0], 11, { animate, duration: 0.8 });
    else this.map.flyToBounds(points, { padding: [40, 40], maxZoom: 12, animate, duration: 0.8 });
  }

  // Підказка будується з елементів (а не HTML-рядка), тож назви безпечно показуються як текст
  private popup(d: DateIdea): HTMLElement {
    const button = document.createElement('button');
    button.type = 'button';
    button.className = 'usty-popup';
    const title = document.createElement('strong');
    title.textContent = d.title;
    const when = document.createElement('span');
    when.textContent = d.completedAt ? new Date(d.completedAt).toLocaleDateString('uk-UA', { day: 'numeric', month: 'long', year: 'numeric' }) : '';
    const more = document.createElement('em');
    more.textContent = 'Відкрити';
    button.append(title, when, more);
    button.addEventListener('click', () => this.open.emit(d));
    return button;
  }
}
