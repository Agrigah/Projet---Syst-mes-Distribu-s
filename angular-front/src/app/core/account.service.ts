import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { API_URL } from './constants';
import { BankAccount } from './models';

@Injectable({ providedIn: 'root' })
export class AccountService {
  private http = inject(HttpClient);
  private base = `${API_URL}/EBANKSERVICE`;

  getAll(): Observable<BankAccount[]> { return this.http.get<BankAccount[]>(`${this.base}/accounts`); }
  /** Retourne le compte avec les infos du client associé. */
  getById(id: string): Observable<BankAccount> { return this.http.get<BankAccount>(`${this.base}/account/${id}`); }
  create(account: BankAccount): Observable<BankAccount> { return this.http.post<BankAccount>(`${this.base}/accounts`, account); }
}
