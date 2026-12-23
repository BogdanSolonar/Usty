import {
  Component,
  DestroyRef,
  ElementRef,
  ViewEncapsulation,
  afterNextRender,
  inject,
  model,
  signal,
  viewChild,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import type * as Leaflet from 'leaflet';
import { Place } from '../../core/models/date.model';
import { DEFAULT_CENTER, DEFAULT_ZOOM, addTiles, loadLeaflet, pinIcon } from './leaflet';

// Вибір місця побачення на мапі: клік по мапі ставить пін (його можна перетягнути),
// "Я тут" — поточне місце з телефона, пошук — за назвою (OpenStreetMap Nominatim).
// [(place)] — обрана точка або null.
@Component({
  selector: 'app-place-picker',
  imports: [FormsModule],
  encapsulation: ViewEncapsulation.None,
  styleUrl: './map.css',
  template: `
    <div class="place-picker">
      <form class="place-search" (ngSubmit)="search()">
        <input
          name="q"
          [(ngModel)]="query"
          placeholder="Знайти місце: «Високий замок, Львів»"
          autocomplete="off"
          aria-label="Пошук місця"
        />
        <button type="submit" class="btn btn-ghost btn-sm" [disabled]="!query.trim() || searching()">
          {{ searching() ? 'Шукаю…' : 'Знайти' }}
        </button>
        <button type="button" class="btn btn-ghost btn-sm" (click)="locate()">Я тут</button>
      </form>
      <div class="usty-map place-map" #mapEl></div>
      <p class="place-hint">
        @if (problem()) {
          <span class="error-text">{{ problem() }}</span>
        } @else if (place()) {
          Точку обрано — її можна перетягнути.
          <button type="button" class="link-btn" (click)="clear()">Прибрати</button>
        } @else {
          Торкніться мапи там, де ви були.
        }
      </p>
    </div>
  `,
  host: { class: 'app-place-picker' },
})
export class PlacePicker {
  place = model<Place | null>(null);

  query = '';
  searching = signal(false);
  problem = signal('');

  private mapEl = viewChild.required<ElementRef<HTMLElement>>('mapEl');
  private L?: typeof Leaflet;
  private map?: Leaflet.Map;
  private marker?: Leaflet.Marker;

  constructor() {
    const destroyRef = inject(DestroyRef);
    afterNextRender(async () => {
      const L = (this.L = await loadLeaflet());
      const start = this.place();
      const map = (this.map = L.map(this.mapEl().nativeElement, { zoomControl: true, attributionControl: true }));
      addTiles(L, map);
      if (start) {
        map.setView([start.latitude, start.longitude], 15);
        this.putMarker(start.latitude, start.longitude);
      } else {
        map.setView(DEFAULT_CENTER, DEFAULT_ZOOM);
      }
      map.on('click', (e: Leaflet.LeafletMouseEvent) => this.choose(e.latlng.lat, e.latlng.lng));
      // мапа у вікні, що щойно відкрилось, — розмір міг змінитися після анімації
      setTimeout(() => map.invalidateSize(), 300);
    });
    destroyRef.onDestroy(() => this.map?.remove());
  }

  // Поточне місце з браузера (на побаченні — найзручніше)
  locate() {
    this.problem.set('');
    if (!navigator.geolocation) {
      this.problem.set('Браузер не вміє визначати місце.');
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        this.choose(pos.coords.latitude, pos.coords.longitude);
        this.map?.setView([pos.coords.latitude, pos.coords.longitude], 16);
      },
      () => this.problem.set('Не вдалося визначити місце — дозвольте доступ до геолокації або оберіть на мапі.'),
      { enableHighAccuracy: true, timeout: 10_000 },
    );
  }

  async search() {
    const q = this.query.trim();
    if (!q || this.searching()) return;
    this.searching.set(true);
    this.problem.set('');
    try {
      const url = `https://nominatim.openstreetmap.org/search?format=jsonv2&limit=1&accept-language=uk&q=${encodeURIComponent(q)}`;
      const found = (await (await fetch(url)).json()) as { lat: string; lon: string }[];
      if (found.length) {
        const lat = Number(found[0].lat), lng = Number(found[0].lon);
        this.map?.setView([lat, lng], 15);
        this.choose(lat, lng);
      } else {
        this.problem.set('Нічого не знайдено — спробуйте інакше або оберіть на мапі.');
      }
    } catch {
      this.problem.set('Пошук зараз недоступний — оберіть місце на мапі.');
    } finally {
      this.searching.set(false);
    }
  }

  clear() {
    this.marker?.remove();
    this.marker = undefined;
    this.place.set(null);
  }

  private choose(lat: number, lng: number) {
    this.problem.set('');
    this.putMarker(lat, lng);
    this.place.set({ latitude: round(lat), longitude: round(lng) });
  }

  private putMarker(lat: number, lng: number) {
    if (!this.L || !this.map) return;
    if (this.marker) {
      this.marker.setLatLng([lat, lng]);
      return;
    }
    this.marker = this.L.marker([lat, lng], { icon: pinIcon(this.L), draggable: true, keyboard: false }).addTo(this.map);
    this.marker.on('dragend', () => {
      const p = this.marker!.getLatLng();
      this.place.set({ latitude: round(p.lat), longitude: round(p.lng) });
    });
  }
}

// 6 знаків після коми — це ~10 см, точніше не треба
function round(value: number): number {
  return Math.round(value * 1e6) / 1e6;
}
