FROM node:22-alpine AS build
WORKDIR /app
COPY package*.json ./
RUN --mount=type=cache,id=ebank-angular-npm,target=/root/.npm,sharing=locked \
    npm ci --prefer-offline --no-audit --no-fund --maxsockets=5 \
    --fetch-retries=5 --fetch-retry-mintimeout=15000 \
    --fetch-retry-maxtimeout=90000 --fetch-timeout=300000
COPY . .
RUN npm run build
FROM nginx:alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/angular-front/browser /usr/share/nginx/html
EXPOSE 80
