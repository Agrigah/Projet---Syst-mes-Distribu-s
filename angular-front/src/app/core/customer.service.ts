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
  createWithAccess(customer: Customer & {username:string;password:string}): Observable<{customerId:number;username:string}> {
    return this.http.post<{customerId:number;username:string}>(API_URL+'/api/client-access',customer);
  }
  createAccess(id:number, username:string, password:string): Observable<{customerId:number;username:string}> {
    return this.http.post<{customerId:number;username:string}>(API_URL+'/api/client-access/'+id,{username,password});
  }
  delete(id: number): Observable<void> { return this.http.delete<void>(`${this.base}/${id}`); }
}
