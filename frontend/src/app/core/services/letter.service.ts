import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { OpenedLetter, SealedLetter } from '../models/letter.model';

// Капсула часу: /api/letters
@Injectable({ providedIn: 'root' })
export class LetterService {
  private http = inject(HttpClient);

  // Конвертики, що вже прийшли мені й чекають відкриття (без тексту)
  waiting(): Observable<SealedLetter[]> {
    return this.http.get<SealedLetter[]>('/api/letters');
  }

  // deliverAt — ISO-час (браузер переводить місцевий час у UTC)
  send(text: string, deliverAt: string): Observable<void> {
    return this.http.post<void>('/api/letters', { text, deliverAt });
  }

  // Відкрити конверт: текст листа; після цього конвертик зникає з головної
  open(id: number): Observable<OpenedLetter> {
    return this.http.post<OpenedLetter>(`/api/letters/${id}/open`, {});
  }
}
