// "Політ" елемента з місця маленького конвертика в куті у його кінцеве місце по центру (і назад).
// Прийом FLIP: елемент уже стоїть на своєму місці, а анімація стартує зі зсуву й масштабу,
// що візуально ставлять його туди, де був конвертик.

const reduceMotion = () => matchMedia('(prefers-reduced-motion: reduce)').matches;

function offset(from: DOMRect, el: HTMLElement): string {
  const to = el.getBoundingClientRect();
  const dx = from.left + from.width / 2 - (to.left + to.width / 2);
  const dy = from.top + from.height / 2 - (to.top + to.height / 2);
  const scale = to.width ? from.width / to.width : 1;
  return `translate(${dx}px, ${dy}px) scale(${scale})`;
}

const EASE = 'cubic-bezier(0.22, 1, 0.36, 1)';

// З конвертика — сюди
export function flyFrom(from: DOMRect, el: HTMLElement, duration = 620): Animation {
  return el.animate([{ transform: offset(from, el), opacity: 0.6 }, { transform: 'none', opacity: 1 }], {
    duration: reduceMotion() ? 0 : duration,
    easing: EASE,
  });
}

// Звідси — назад у конвертик (наприклад, лист "складається" й летить у куток після надсилання)
export function flyTo(to: DOMRect, el: HTMLElement, duration = 520): Promise<unknown> {
  return el
    .animate([{ transform: 'none', opacity: 1 }, { transform: offset(to, el), opacity: 0 }], {
      duration: reduceMotion() ? 0 : duration,
      easing: 'cubic-bezier(0.5, 0, 0.75, 0)',
      fill: 'forwards',
    })
    .finished.catch(() => undefined);
}
