# Hostinger VPS Initial Server Setup

1. **Provision Ubuntu 24.04 LTS** on Hostinger VPS and create a non-root sudo user (`deploy`).
2. **Install Docker Engine & Compose Plugin:**
   ```bash
   curl -fsSL https://get.docker.com | sh
   sudo usermod -aG docker deploy
   ```
3. **Install Nginx & Certbot:**
   ```bash
   sudo apt-get update && sudo apt-get install -y nginx certbot python3-certbot-nginx ufw
   ```
4. **Configure Persistent Directories:**
   ```bash
   sudo mkdir -p /data/f2c/uploads /var/backups/f2c /var/www/certbot /opt/f2c
   sudo chown -R 1000:1000 /data/f2c/uploads
   sudo chown -R deploy:deploy /opt/f2c /var/backups/f2c
   ```
5. **Configure UFW Firewall (keep SSH open first!):**
   ```bash
   sudo ufw allow OpenSSH
   sudo ufw allow 'Nginx Full'
   sudo ufw enable
   ```
6. **Configure DNS Records:** Point `A` records for `example.com`, `admin.example.com`, and `api.example.com` to the VPS public IPv4 address.
7. **Install Nginx Config & Issue SSL Certificates (after DNS propagates):**
   ```bash
   sudo cp infrastructure/nginx/hostinger-vps.conf /etc/nginx/sites-available/f2c.conf
   # Edit server_name placeholders in /etc/nginx/sites-available/f2c.conf
   sudo ln -sf /etc/nginx/sites-available/f2c.conf /etc/nginx/sites-enabled/f2c.conf
   sudo nginx -t && sudo systemctl reload nginx
   sudo certbot --nginx -d example.com -d admin.example.com -d api.example.com
   ```
