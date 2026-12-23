import { Component, input } from '@angular/core';

// Намальований конвертик (лише CSS): задня стінка, лист усередині, передня "кишеня" і клапан.
// open — клапан відкидається, а лист трохи виїжджає вгору. Розмір задає батько через ширину,
// усе всередині у відсотках, тож той самий конверт і маленький у куті, і великий по центру.
//   paper — крафтовий, для "написати лист"; love — рожевий із сургучною печаткою, для отриманого.
@Component({
  selector: 'app-envelope',
  styleUrl: './envelope.css',
  host: { '[class.love]': "variant() === 'love'", '[class.open]': 'open()' },
  template: `
    <span class="back"></span>
    <span class="letter"><span class="lines"></span></span>
    <span class="pocket"></span>
    <span class="flap"></span>
    @if (variant() === 'love') {
      <span class="seal">
        <svg viewBox="0 0 24 24" aria-hidden="true">
          <path
            d="M12 20.5s-7-4.3-9-8.7C1.6 8.6 3.5 5 7 5c2 0 3.3 1 4 2.2.7-1.2 2-2.2 4-2.2 3.5 0 5.4 3.6 4 6.8-2 4.4-9 8.7-9 8.7z"
          />
        </svg>
      </span>
    }
  `,
})
export class Envelope {
  variant = input<'paper' | 'love'>('paper');
  open = input(false);
}
