# Nginx reverse proxy for Avna Gems

`avna-gems.conf` fronts the whole deployment (Requirement 10.1):

- Terminates TLS on port 443.
- Redirects all plain HTTP (port 80) to the equivalent HTTPS URL, except
  `/.well-known/acme-challenge/` so Let's Encrypt renewals keep working.
- Proxies `/api/` to the Spring Boot API on `127.0.0.1:8080`, forwarding
  `X-Forwarded-For`, `X-Forwarded-Proto`, and `X-Forwarded-Host`.
- Serves the built SPA (`frontend/dist`) with a history-mode fallback to
  `index.html`, long-lived caching for hashed `/assets/`, gzip, and HSTS.

## Setup

1. Substitute your domain. Either edit `DOMAIN` in place, or:

   ```bash
   export DOMAIN=avnagems.com
   envsubst '$DOMAIN' < avna-gems.conf | sudo tee /etc/nginx/conf.d/avna-gems.conf
   ```

2. Issue certificates (paths in the config match certbot defaults):

   ```bash
   sudo certbot certonly --webroot -w /var/www/certbot -d "$DOMAIN"
   ```

   Tip for first-time setup: certbot needs port 80 serving the challenge
   before the cert exists, so you may need to start nginx with only the
   port-80 server block (or use `certbot certonly --standalone`) once,
   then enable the full config.

3. Deploy the frontend build:

   ```bash
   cd frontend && npm run build
   sudo rsync -a --delete dist/ /var/www/avna-gems/
   ```

4. Validate and reload:

   ```bash
   sudo nginx -t && sudo nginx -s reload
   ```

## Running nginx via Docker Compose (optional)

The repo's `docker-compose.yml` currently only runs postgres for local
development; the API runs on the host, so the config proxies to
`127.0.0.1:8080`. If you later containerize the deployment, add a service
like the one below and change the `proxy_pass` upstream to the backend
service name (e.g. `http://backend:8080`):

```yaml
  nginx:
    image: nginx:stable-alpine
    ports:
      - "80:80"
      - "443:443"
    volumes:
      - ./deploy/nginx/avna-gems.conf:/etc/nginx/conf.d/avna-gems.conf:ro
      - ./frontend/dist:/var/www/avna-gems:ro
      - /etc/letsencrypt:/etc/letsencrypt:ro
      - certbot-webroot:/var/www/certbot
```

(Declare `certbot-webroot` under the top-level `volumes:` key alongside
`pgdata`, and share it with whatever container runs certbot renewals.)
