import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { DateIdea, DatePhoto, Place } from '../models/date.model';
import { EntryRequest } from '../models/entry.model';

// Побачення: /api/dates
@Injectable({ providedIn: 'root' })
export class DateService {
  private http = inject(HttpClient);

  // Активні (ідеї + заплановані)
  active(): Observable<DateIdea[]> {
    return this.http.get<DateIdea[]>('/api/dates');
  }

  // Реалізовані (Історія)
  history(): Observable<DateIdea[]> {
    return this.http.get<DateIdea[]>('/api/dates', { params: { view: 'history' } });
  }

  create(request: EntryRequest): Observable<DateIdea> {
    return this.http.post<DateIdea>('/api/dates', request);
  }

  update(id: number, request: EntryRequest): Observable<DateIdea> {
    return this.http.put<DateIdea>(`/api/dates/${id}`, request);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`/api/dates/${id}`);
  }

  // "Реалізувати": дата + примітка (+ таємне). Бекенд надсилає сповіщення в Telegram
  // (для таємного — без назви).
  plan(id: number, plannedDate: string, note: string, secret: boolean): Observable<DateIdea> {
    return this.http.post<DateIdea>(`/api/dates/${id}/plan`, { plannedDate, note, secret });
  }

  cancelPlan(id: number): Observable<DateIdea> {
    return this.http.delete<DateIdea>(`/api/dates/${id}/plan`);
  }

  // "Реалізовано": побачення переходить в Історію (place — точка на мапі, необов'язково)
  complete(id: number, completedAt: string, place: Place | null = null): Observable<DateIdea> {
    return this.http.post<DateIdea>(`/api/dates/${id}/complete`, { completedAt, place });
  }

  // Точка на мапі побачень; null — прибрати
  setPlace(id: number, place: Place | null): Observable<DateIdea> {
    return this.http.put<DateIdea>(`/api/dates/${id}/place`, place ?? { latitude: null, longitude: null });
  }

  // Моя записка "що сподобалося найбільше" (створити або змінити)
  writeNote(id: number, text: string): Observable<DateIdea> {
    return this.http.put<DateIdea>(`/api/dates/${id}/notes/me`, { text });
  }

  // Одне фото за запит — так можна показувати прогрес і бал кожного фото одразу
  uploadPhoto(dateId: number, file: File): Observable<DatePhoto[]> {
    const form = new FormData();
    form.append('files', file);
    return this.http.post<DatePhoto[]>(`/api/dates/${dateId}/photos`, form);
  }

  deletePhoto(dateId: number, photoId: number): Observable<void> {
    return this.http.delete<void>(`/api/dates/${dateId}/photos/${photoId}`);
  }
}
