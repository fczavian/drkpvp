FROM eclipse-temurin:21-jre-jammy AS jre
FROM node:24-bookworm-slim
COPY --from=jre /opt/java/openjdk /opt/java/openjdk
ENV JAVA_HOME=/opt/java/openjdk PATH="/opt/venv/bin:/opt/java/openjdk/bin:${PATH}" HOME=/home/container LIBGL_ALWAYS_SOFTWARE=1 ALSOFT_DRIVERS=null
RUN apt-get update && apt-get install -y --no-install-recommends python3-venv ca-certificates xvfb xauth xkb-data libgl1-mesa-dri libgl1 libglx-mesa0 libxrandr2 libxinerama1 libxcursor1 libxi6 libxxf86vm1 libasound2 libxtst6 libfontconfig1 fonts-dejavu-core libgtk-3-0 tini && rm -rf /var/lib/apt/lists/* && python3 -m venv /opt/venv
RUN --mount=type=secret,id=ca,target=/tmp/ca.pem if [ -f /tmp/ca.pem ]; then export PIP_CERT=/tmp/ca.pem; fi; pip install --no-cache-dir minecraft-launcher-lib==8.0
ADD --checksum=sha256:758796d8fdea3c095a6899865e50a7a80b99d12d63a6e0e881ac14dcb1da51c2 --chmod=0755 https://github.com/cloudflare/cloudflared/releases/download/2026.12.2/cloudflared-linux-amd64 /usr/local/bin/cloudflared
RUN cloudflared --version
WORKDIR /opt/darkmc
COPY package*.json ./
RUN --mount=type=secret,id=ca,target=/tmp/ca.pem if [ -f /tmp/ca.pem ]; then export NODE_EXTRA_CA_CERTS=/tmp/ca.pem; fi; npm ci --omit=dev --ignore-scripts --no-audit --no-fund
COPY --chmod=0644 remote.mjs tools.mjs viewer.mjs launch.py start.sh PracticeCapture.jar ./
RUN mkdir -p /home/container && chown node:node /home/container && chmod 755 start.sh && chmod 644 package*.json
WORKDIR /home/container
USER node
ENTRYPOINT ["/usr/bin/tini","-g","--","/opt/darkmc/start.sh"]
