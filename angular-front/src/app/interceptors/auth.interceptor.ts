import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { from, switchMap } from 'rxjs';
import { AuthService } from '../core/auth.service';
import { API_URL } from '../core/constants';
export const authInterceptor:HttpInterceptorFn=(req,next)=>{
 const auth=inject(AuthService);
 if(!req.url.startsWith(API_URL+'/'))return next(req);
 return from(auth.access()).pipe(switchMap(token=>next(req.clone({setHeaders:{Authorization:'Bearer '+token}}))));
};
