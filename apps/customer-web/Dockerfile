# syntax=docker/dockerfile:1

FROM node:22-alpine AS build
WORKDIR /app

ARG VITE_API_BASE_URL=/api/v1
ENV VITE_API_BASE_URL=${VITE_API_BASE_URL}

COPY package.json package-lock.json ./
COPY apps/customer-web/package.json ./apps/customer-web/
COPY apps/admin-web/package.json ./apps/admin-web/
COPY apps/mobile/package.json ./apps/mobile/
RUN npm ci --workspace apps/customer-web --include-workspace-root=false

COPY apps/customer-web ./apps/customer-web
RUN npm run build --workspace apps/customer-web

FROM nginx:1.27-alpine
COPY --from=build /app/apps/customer-web/dist /usr/share/nginx/html
RUN printf 'server {\n  listen 80;\n  root /usr/share/nginx/html;\n  index index.html;\n  location / { try_files $uri $uri/ /index.html; }\n}\n' > /etc/nginx/conf.d/default.conf \
 && apk add --no-cache libcap \
 && setcap 'cap_net_bind_service=+ep' /usr/sbin/nginx \
 && chown -R nginx:nginx /var/cache/nginx /var/log/nginx /etc/nginx/conf.d \
 && touch /var/run/nginx.pid && chown nginx:nginx /var/run/nginx.pid
USER nginx
EXPOSE 80
HEALTHCHECK --interval=30s --timeout=3s --retries=3 CMD wget -qO- http://127.0.0.1:80/ >/dev/null || exit 1
