import { Component, ElementRef, OnDestroy, ViewChild, effect, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { MarkdownComponent } from 'ngx-markdown';
import { Subscription } from 'rxjs';
import { BotService } from '../../core/bot.service';

interface ChatMessage {
  id: number;
  role: 'user' | 'bot';
  content: string;
  time: Date;
  streaming?: boolean;
  error?: boolean;
}

@Component({
  selector: 'app-bot',
  imports: [FormsModule, MarkdownComponent, DatePipe],
  templateUrl: './bot.component.html'
})
export class BotComponent implements OnDestroy {
  private bot = inject(BotService);
  private seq = 0;
  private sub?: Subscription;
  private conversationId = this.newConversationId();

  @ViewChild('scrollBox') private scrollBox?: ElementRef<HTMLElement>;

  messages = signal<ChatMessage[]>([]);
  draft = '';
  busy = signal(false);

  suggestions = [
    { icon: 'bi-people', text: 'Liste tous les clients' },
    { icon: 'bi-credit-card', text: 'Affiche tous les comptes bancaires' },
    { icon: 'bi-cash-coin', text: 'Quel est le solde total de tous les comptes ?' },
    { icon: 'bi-person-lines-fill', text: 'Donne-moi les comptes du client Fatima' }
  ];

  constructor() {
    effect(() => {
      this.messages();
      setTimeout(() => {
        const el = this.scrollBox?.nativeElement;
        if (el) el.scrollTo({ top: el.scrollHeight, behavior: 'smooth' });
      });
    });
  }

  send(text?: string) {
    const query = (text ?? this.draft).trim();
    if (!query || this.busy()) return;
    this.draft = '';
    const botId = ++this.seq + 1;
    this.seq = botId;
    this.messages.update(list => [
      ...list,
      { id: botId - 1, role: 'user', content: query, time: new Date() },
      { id: botId, role: 'bot', content: '', time: new Date(), streaming: true }
    ]);
    this.busy.set(true);

    this.sub = this.bot.stream(query, this.conversationId).subscribe({
      next: content => this.patch(botId, { content }),
      error: (err: {status?: number}) => {
        const status=err?.status ?? 0;
        const detail: Record<number, string> = {
          0: 'Connexion à la Gateway impossible.',
          401: 'Session expirée. Reconnectez-vous.',
          403: 'Accès réservé au conseiller.',
          404: 'Route ou service assistant introuvable.',
          429: 'Quota Gemini atteint. Réessayez plus tard.',
          500: 'Erreur interne du service assistant. Consultez les logs ebankbot.',
          502: 'La Gateway ne peut pas joindre ebankbot.',
          503: 'Service ebankbot indisponible.',
          504: 'Délai de réponse dépassé.'
        };
        this.patch(botId, {
          content: `Erreur assistant ${status ? '(HTTP '+status+')' : '(réseau)'}. ${detail[status] || 'Vérifiez les logs du service ebankbot.'}`,
          streaming: false,
          error: true
        });
        this.busy.set(false);
      },
      complete: () => { this.patch(botId, { streaming: false }); this.busy.set(false); }
    });
  }

  stop() {
    this.sub?.unsubscribe();
    this.messages.update(list => list.map(m => (m.streaming ? { ...m, streaming: false } : m)));
    this.busy.set(false);
  }

  clear() {
    this.stop();
    this.messages.set([]);
    this.conversationId = this.newConversationId(); // réinitialise aussi la mémoire de l'agent
  }

  onEnter(event: KeyboardEvent) {
    if (event.shiftKey) return;
    event.preventDefault();
    this.send();
  }

  ngOnDestroy() { this.sub?.unsubscribe(); }

  private patch(id: number, changes: Partial<ChatMessage>) {
    this.messages.update(list => list.map(m => (m.id === id ? { ...m, ...changes } : m)));
  }

  private newConversationId(): string {
    return 'web-' + (crypto.randomUUID?.() ?? Date.now().toString(36));
  }
}
