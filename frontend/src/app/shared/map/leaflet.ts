import type * as Leaflet from 'leaflet';

// Leaflet вантажиться окремим шматком лише там, де є мапа (основний бандл не росте).
// Тайли OpenStreetMap (без ключів); у map.css вони трохи приглушені під теплу палітру.
let loading: Promise<typeof Leaflet> | null = null;

export function loadLeaflet(): Promise<typeof Leaflet> {
  loading ??= import('leaflet').then((m) => ((m as unknown as { default?: typeof Leaflet }).default ?? m) as typeof Leaflet);
  return loading;
}

export function addTiles(L: typeof Leaflet, map: Leaflet.Map) {
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
    maxZoom: 19,
    className: 'usty-tiles',
    attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
  }).addTo(map);
}

// Україна цілком — коли точок ще немає
export const DEFAULT_CENTER: [number, number] = [48.6, 31.2];
export const DEFAULT_ZOOM = 5;

// Пін-сердечко (або кружечок з фото побачення) — звичайний HTML, стилі в map.css
export function pinIcon(L: typeof Leaflet, photoUrl: string | null = null): Leaflet.DivIcon {
  const inner = photoUrl
    ? `<img src="${encodeURI(photoUrl)}" alt="" onerror="this.remove()" />`
    : '<svg viewBox="0 0 24 24" width="16" height="16" fill="currentColor" aria-hidden="true"><path d="M12 21s-7.5-4.6-9.6-9.3C.9 8.3 3 4.5 6.7 4.5c2.1 0 3.5 1.1 4.3 2.4.8-1.3 2.2-2.4 4.3-2.4 3.7 0 5.8 3.8 4.3 7.2C19.5 16.4 12 21 12 21z"/></svg>';
  return L.divIcon({
    className: 'usty-pin' + (photoUrl ? ' with-photo' : ''),
    html: `<span class="usty-pin-dot">${inner}</span>`,
    iconSize: [40, 48],
    iconAnchor: [20, 46],
    popupAnchor: [0, -42],
  });
}
