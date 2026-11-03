import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { API_URL } from './constants';
import { Customer } from './models';

@Injectable({ providedIn: 'root' })
export class CustomerService {
  private http = inject(HttpClient);
  private base = `${API_URL}/CUSTOMERSERVICE/customers`;

  getAll(): Observable<Customer[]> { return this.http.get<Customer[]>(this.base); }
  getById(id: number): Observable<Customer> { return this.http.get<Customer>(`${this.base}/${id}`); }
  create(customer: Customer): Observable<Customer> { return this.http.post<Customer>(this.base, customer); }
  delete(id: number): Observable<void> { return this.http.delete<void>(`${this.base}/${id}`); }
}
