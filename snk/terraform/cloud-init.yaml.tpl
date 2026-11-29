#cloud-config
# First boot: install Docker, fetch the project, create fresh secrets on the VM, start everything.
package_update: true
packages:
  - git
  - docker.io
  - docker-compose-v2
  - docker-buildx
runcmd:
  - fallocate -l 4G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
  - systemctl enable --now docker
  - git clone --depth 1 ${repo_url} /opt/bibliotech
  - |
    cd /opt/bibliotech/snk
    umask 077
    printf 'DB_PASSWORD=%s\nJWT_SECRET=%s\nINTERNAL_API_KEY=%s\n' "$(openssl rand -hex 16)" "$(openssl rand -hex 48)" "$(openssl rand -hex 24)" > secrets.properties
    WEB_PORT=0.0.0.0:80 GATEWAY_PORT=0.0.0.0:8080 docker compose --env-file secrets.properties up -d --build
