# Frontend: compila Angular y lo sirve con nginx. nginx reenvía /api al servicio "app".
FROM node:24-alpine AS build
WORKDIR /web
COPY package.json package-lock.json .npmrc ./
RUN npm ci
COPY . .
RUN npm run build

FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY seguridad.inc /etc/nginx/conf.d/seguridad.inc
COPY --from=build /web/dist/frontend/browser /usr/share/nginx/html
EXPOSE 80
