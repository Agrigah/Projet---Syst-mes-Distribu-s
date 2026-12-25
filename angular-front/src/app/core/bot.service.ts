import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { API_URL } from './constants';

@Injectable({ providedIn: 'root' })
export class BotService {
  private http = inject(HttpClient);
  private base = `${API_URL}/EBANKBOT`;

  /** Appel synchrone côté serveur, pour terminer les appels MCP avant de répondre. */
  stream(query: string, conversationId: string): Observable<string> {
    const params = new HttpParams().set('query', query).set('conversationId', conversationId);
    return this.http.get(`${this.base}/chat`, { params, responseType: 'text' });
  }
}
