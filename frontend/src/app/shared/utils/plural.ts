// Українські форми числа: plural(1, 'день', 'дні', 'днів') -> 'день'; 2 -> 'дні'; 5, 11 -> 'днів'; 21 -> 'день'
export function plural(n: number, one: string, few: string, many: string): string {
  const mod100 = Math.abs(n) % 100;
  const mod10 = mod100 % 10;
  if (mod100 >= 11 && mod100 <= 14) return many;
  if (mod10 === 1) return one;
  return mod10 >= 2 && mod10 <= 4 ? few : many;
}

export const days = (n: number) => plural(n, 'день', 'дні', 'днів');
