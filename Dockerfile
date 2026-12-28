# Base images are pinned to an exact version and digest. Update version and digest together.
FROM gradle:9.9.4-jdk21@sha256:19299915aea1616dbc8d366516f60ca5f7c0d6f150b36146c9ba00bb801e2ed2 AS build
COPY --chown=gradle:gradle . /swissqr-api
WORKDIR /swissqr-api
RUN gradle --no-daemon distTar
WORKDIR /swissqr-api/build/distributions
RUN tar -xf ./swissqr-bin.tar

FROM eclipse-temurin:21.0.13.1_2-jre@sha256:29a28010cbba870b62ada5c495c258393aef8476c9ba886059de4901024bbd6b

# The service is configured through the following environment variables (see README.md). Empty variables are
# ignored, i.e., the value from the (optional) configuration file /data/config.json or the default is used.
#
# SWISSQR_KEYS must be provided when the container is started (docker run -e SWISSQR_KEYS=...), unless a
# configuration file is mounted. Do not bake API keys or passwords into the image.
ENV SWISSQR_KEYS="" \
    SWISSQR_PORT=8081 \
    SWISSQR_SSL_KEYSTORE="" \
    SWISSQR_SSL_KEYSTORE_PASSWORD="" \
    SWISSQR_SSL_PORT="" \
    SWISSQR_SSL_ENFORCE="" \
    SWISSQR_LOG_CONFIG=""

# The service runs as an unprivileged user, with /data as its working directory (optional config, key store and logs).
RUN useradd --system --create-home --home-dir /data swissqr
COPY --from=build /swissqr-api/build/distributions/swissqr-bin /swissqr-bin

USER swissqr
WORKDIR /data

# HTTP (SWISSQR_PORT) and HTTPS (SWISSQR_SSL_PORT, defaults to 8443 and is only served if a key store is provided).
EXPOSE 8081 8443

ENTRYPOINT ["/swissqr-bin/bin/SwissQRService", "/data/config.json"]
