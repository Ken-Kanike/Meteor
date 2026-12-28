# Builds the Meteor web app image for the local and Kubernetes stacks. Build from the repository root:
#   docker build -f meteor-web/Dockerfile -t meteor-web .
# The hosted service serves the same build from Vercel instead.

FROM node:22-alpine AS build
WORKDIR /src
COPY meteor-web/package.json meteor-web/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY meteor-web/ ./
RUN npx ng build

FROM nginxinc/nginx-unprivileged:1.29-alpine
LABEL org.opencontainers.image.title="Meteor web" \
      org.opencontainers.image.source="https://github.com/Ken-Kanike/Meteor" \
      org.opencontainers.image.licenses="MIT"
# Pick up security fixes released since the base image was built.
USER root
RUN apk upgrade --no-cache
COPY meteor-web/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /src/dist/meteor-web/browser /usr/share/nginx/html
USER 101
EXPOSE 8080
