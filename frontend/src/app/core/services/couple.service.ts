import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { CoupleInfo } from '../models/couple.model';

// Моя пара: /api/couple
@Injectable({ providedIn: 'root' })
export class CoupleService {
  private http = inject(HttpClient);

  mine(): Observable<CoupleInfo> {
    return this.http.get<CoupleInfo>('/api/couple');
  }
}
