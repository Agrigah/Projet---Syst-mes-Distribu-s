import { Component, inject, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient, HttpParams } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { AuthService } from '../../core/auth.service';
import { API_URL } from '../../core/constants';
import { ActivatedRoute, RouterLink } from '@angular/router';
interface Credit { reference:string; clientId:string; amount:number; duration:number; channel:string; status:string; submittedAt:string; decidedAt:string|null; reason:string|null; }
interface Stats {pending:number; accepted:number; refused:number; averageHours:number|null;}
interface Notice {eventId:string;reference:string;status:string;reason:string;createdAt:string;}
@Component({selector:'app-credits',imports:[CommonModule,FormsModule,RouterLink],templateUrl:'./credits.component.html'})
export class CreditsComponent implements OnInit {
 auth=inject(AuthService); http=inject(HttpClient); base=API_URL+'/api/credits';
 private route=inject(ActivatedRoute);
 view:string=this.route.snapshot.data['view'] || 'overview';
 requests:Credit[]=[]; notifications:Notice[]=[]; stats:Stats={pending:0,accepted:0,refused:0,averageHours:null};
 amount:number|null=null; duration:number|null=null; draft:{amount:number;duration:number;requestId:string}|null=null;
 from='';to='';code='';linked=false;error='';message='';busy=false; reasons:Record<string,string|undefined>={};
 loading=false; requestsLoaded=false; noticesLoaded=false; linkLoaded=false; statsLoaded=false;
 search=''; statusFilter='ALL';
 get pending(){return this.requests.filter(c=>c.status==='PENDING').length;}
 get accepted(){return this.requests.filter(c=>c.status==='ACCEPTED').length;}
 get refused(){return this.requests.filter(c=>c.status==='REFUSED').length;}
 get filteredRequests(){
  const query=this.search.trim().toLowerCase();
  return this.requests.filter(c=>(this.statusFilter==='ALL'||c.status===this.statusFilter)&&
   (!query||[c.reference,c.channel,c.clientId,String(c.amount),this.status(c.status)].some(v=>String(v??'').toLowerCase().includes(query))));
 }
 get shownRequests(){return !this.auth.advisor&&this.view==='overview'?this.requests.slice(0,5):this.filteredRequests;}
 get initials(){return this.auth.username?.slice(0,2).toUpperCase()||'EB';}
 get averageDelay(){const h=this.stats.averageHours;if(h===null)return '—';if(h<1)return Math.round(h*60)+' min';return h.toLocaleString('fr-FR',{maximumFractionDigits:2})+' h';}
 ngOnInit(){void this.load();}
 status(s:string){return ({PENDING:'En attente',ACCEPTED:'Acceptée',REFUSED:'Refusée'} as Record<string,string>)[s]||s;}
 async load(){
  if(this.loading)return;
  this.loading=true;this.error='';
  const failures:string[]=[];
  const capture=async(label:string,task:()=>Promise<void>)=>{
   try{await task();}catch(e){const status=(e as {status?:number})?.status;failures.push(label+(status?' (HTTP '+status+')':''));}
  };
  if(this.auth.advisor){
   this.requestsLoaded=false;this.statsLoaded=false;
   let params=new HttpParams();if(this.from)params=params.set('from',this.from);if(this.to)params=params.set('to',this.to);
   await Promise.all([
    capture('Demandes de crédit',async()=>{this.requests=await firstValueFrom(this.http.get<Credit[]>(this.base+'/advisor/requests',{params}));this.requestsLoaded=true;}),
    capture('Tableau de bord',async()=>{this.stats=await firstValueFrom(this.http.get<Stats>(this.base+'/advisor/dashboard',{params}));this.statsLoaded=true;})
   ]);
  }else if(this.auth.customer){
   const tasks:Promise<void>[]=[];
   if(['overview','requests'].includes(this.view))tasks.push(capture('Demandes de crédit',async()=>{this.requests=await firstValueFrom(this.http.get<Credit[]>(this.base));this.requestsLoaded=true;}));
   if(['overview','notifications'].includes(this.view))tasks.push(capture('Notifications',async()=>{this.notifications=await firstValueFrom(this.http.get<Notice[]>(API_URL+'/api/notifications'));this.noticesLoaded=true;}));
   if(['overview','telegram','profile'].includes(this.view))tasks.push(capture('Association Telegram',async()=>{this.linked=(await firstValueFrom(this.http.get<{linked:boolean}>(this.base+'/telegram/link'))).linked;this.linkLoaded=true;}));
   await Promise.all(tasks);
  }
  if(failures.length)this.error='Chargement incomplet : '+failures.join(', ')+'. Vérifiez le démarrage des services puis actualisez.';
  this.loading=false;
 }
 fail(e:unknown){const x=e as {status?:number};this.error='Erreur API'+(x?.status?' ('+x.status+')':'')+'. Vérifiez vos droits, les données et le démarrage des services.';}
 prepare(){this.error='';this.message='';if(this.amount===null||this.amount<=0||this.amount>1e9||Math.abs(this.amount*100-Math.round(this.amount*100))>0.0001||this.duration===null||!Number.isInteger(this.duration)||this.duration<1||this.duration>360){this.error='Montant positif (max. 1 milliard, 2 décimales), durée de 1 à 360 mois.';return;}this.draft={amount:this.amount,duration:this.duration,requestId:crypto.randomUUID()};}
 async confirm(){if(!this.draft||this.busy)return;this.busy=true;this.error='';try{const c=await firstValueFrom(this.http.post<Credit>(this.base,this.draft));this.message='Demande enregistrée : '+c.reference;this.draft=null;this.amount=null;this.duration=null;await this.load();}catch(e){this.fail(e);}finally{this.busy=false;}}
 async decide(c:Credit,status:string){if(this.busy||!this.reasons[c.reference]?.trim())return;this.busy=true;try{await firstValueFrom(this.http.post(this.base+'/advisor/'+c.reference+'/decision',{status,reason:this.reasons[c.reference]}));this.message='Décision enregistrée : '+c.reference;await this.load();}catch(e){this.fail(e);}finally{this.busy=false;}}
 async issue(){if(this.busy)return;this.busy=true;this.error='';this.message='';try{this.code=(await firstValueFrom(this.http.post<{code:string}>(this.base+'/telegram/code',{}))).code;}catch(e){this.fail(e);}finally{this.busy=false;}}
 async unlink(){if(this.busy||this.loading)return;this.busy=true;this.error='';try{await firstValueFrom(this.http.delete(this.base+'/telegram/link'));this.code='';await this.load();}catch(e){this.fail(e);}finally{this.busy=false;}}
 clearFilters(){this.from='';this.to='';this.statusFilter='ALL';this.search='';void this.load();}
 async copyCode(){try{await navigator.clipboard.writeText('/link '+this.code);this.message='Commande copiée.';}catch{this.error='Copiez manuellement la commande affichée.';}}
}
