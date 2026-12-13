# Hostinger VPS Security & Hardening Checklist

- **SSH Access:** Use ED25519 keys only; disable `PasswordAuthentication` in `/etc/ssh/sshd_config` **only after** verifying key-based login in a second active session.
- **Firewall (`ufw`):** Allow only `22/tcp` (OpenSSH), `80/tcp`, and `443/tcp`.
- **Internal Ports Only:** `mysql` (`3306`) and optional `redis` (`6379`) are bound strictly to `f2c-internal` Docker bridge — never exposed publicly. `backend` (`8080`), `customer-web` (`3001`), and `admin-web` (`3002`) bind to `127.0.0.1` only, fronted by Nginx.
- **HTTPS & Security Headers:** Certbot TLS + `X-Frame-Options`, `X-Content-Type-Options`, `Referrer-Policy`, and Nginx `limit_req` (`20r/s`, burst `40`).
- **Secrets:** Keep `.env` at `chmod 600`; never commit `.env` or private keys.
- **Log Rotation & Monitoring:** Docker `json-file` logs + `df -h` / `free -m` / `docker compose ps` + `/actuator/health` check.
