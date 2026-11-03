import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpDownloadProgressEvent, HttpEventType, HttpParams } from '@angular/common/http';
import { Observable, filter, map } from 'rxjs';
import { API_URL } from './constants';

@Injectable({ providedIn: 'root' })
export class BotService {
  private http = inject(HttpClient);
  private base = `${API_URL}/EBANKBOT`;

  /** Réponse en streaming : émet le texte cumulé à chaque morceau reçu. */
  stream(query: string, conversationId: string): Observable<string> {
    const params = new HttpParams().set('query', query).set('conversationId', conversationId);
    return this.http
      .get(`${this.base}/chatStream`, { params, responseType: 'text', observe: 'events', reportProgress: true })
      .pipe(
        map(event => {
          if (event.type === HttpEventType.DownloadProgress) {
            return (event as HttpDownloadProgressEvent).partialText ?? '';
          }
          if (event.type === HttpEventType.Response) {
            return event.body ?? '';
          }
          return null;
        }),
        filter((text): text is string => text !== null)
      );
  }
}
