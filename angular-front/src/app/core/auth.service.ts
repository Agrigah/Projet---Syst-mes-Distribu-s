import { Injectable } from '@angular/core';
const base = 'http://localhost:8080/realms/ebank/protocol/openid-connect';
const client = 'ebank-angular';
const redirect = window.location.origin + '/';
const b64 = (bytes: Uint8Array) => btoa(String.fromCharCode(...bytes)).replace(/\+/g,'-').replace(/\//g,'_').replace(/=+$/,'');
@Injectable({providedIn:'root'})
export class AuthService {
  token = ''; private refreshToken = ''; private idToken = ''; private expires = 0; private refreshing?: Promise<void>;
  username = ''; roles: string[] = []; error = '';
  get advisor(){return this.roles.includes('CONSEILLER');} get customer(){return this.roles.includes('CLIENT');}
  async init(){
    const query = new URLSearchParams(location.search);
    if(query.has('error')){this.error='Connexion refusée. Réessayez.';history.replaceState({},'',redirect);return;}
    if(!query.has('code')) return;
    const state = sessionStorage.getItem('oidc_state'); const verifier = sessionStorage.getItem('oidc_verifier');
    sessionStorage.removeItem('oidc_state');sessionStorage.removeItem('oidc_verifier');history.replaceState({},'',redirect);
    if(!state || query.get('state')!==state || !verifier){this.error='État de connexion invalide.';return;}
    try{await this.exchange({grant_type:'authorization_code',code:query.get('code')!,redirect_uri:redirect,code_verifier:verifier});}catch{this.error='Connexion Keycloak échouée.';}
  }
  async login(){const state=b64(crypto.getRandomValues(new Uint8Array(32)));const verifier=b64(crypto.getRandomValues(new Uint8Array(48)));const challenge=b64(new Uint8Array(await crypto.subtle.digest('SHA-256',new TextEncoder().encode(verifier))));sessionStorage.setItem('oidc_state',state);sessionStorage.setItem('oidc_verifier',verifier);location.assign(base+'/auth?'+new URLSearchParams({client_id:client,redirect_uri:redirect,response_type:'code',response_mode:'query',scope:'openid',state,code_challenge:challenge,code_challenge_method:'S256'}));}
  private async exchange(fields:Record<string,string>){const r=await fetch(base+'/token',{method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded'},body:new URLSearchParams({client_id:client,...fields})});if(!r.ok)throw Error('OIDC');const t=await r.json();this.token=t.access_token;this.refreshToken=t.refresh_token;this.idToken=t.id_token||this.idToken;this.expires=Date.now()+Number(t.expires_in)*1000;const payload=this.token.split('.')[1].replace(/-/g,'+').replace(/_/g,'/');const claims=JSON.parse(new TextDecoder().decode(Uint8Array.from(atob(payload),c=>c.charCodeAt(0))));this.username=claims.preferred_username;this.roles=claims.realm_access?.roles||[];}
  async access(){if(!this.token)throw Error('Non connecté');if(Date.now()>this.expires-30000){this.refreshing??=this.exchange({grant_type:'refresh_token',refresh_token:this.refreshToken}).finally(()=>this.refreshing=undefined);try{await this.refreshing;}catch{this.token='';this.refreshToken='';this.roles=[];await this.login();throw Error('Session expirée');}}return this.token;}
  logout(){const q=new URLSearchParams({client_id:client,post_logout_redirect_uri:redirect});if(this.idToken)q.set('id_token_hint',this.idToken);this.token='';this.refreshToken='';this.roles=[];location.assign(base+'/logout?'+q);}
}
