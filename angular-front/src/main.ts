import { bootstrapApplication } from '@angular/platform-browser';
import { appConfig } from './app/app.config';
import { AppComponent } from './app/app.component';

// Keep the local OIDC callback and PKCE session on the registered origin.
// Docker Desktop can open the published port using 127.0.0.1 instead.
if (window.location.protocol === 'http:' &&
    window.location.hostname === '127.0.0.1' &&
    window.location.port === '4200') {
  const canonical = new URL(window.location.href);
  canonical.hostname = 'localhost';
  window.location.replace(canonical.href);
} else {
  bootstrapApplication(AppComponent, appConfig)
    .catch((err) => console.error(err));
}
