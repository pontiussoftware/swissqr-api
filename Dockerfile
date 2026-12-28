FROM gradle:9.9.4-jdk21 AS build

# The version of the service. It is derived from git, which is not available within the image. Hence, it is
# passed as build argument: docker build --build-arg SWISSQR_VERSION=$(./gradlew -q printVersion) .
ARG SWISSQR_VERSION=""

COPY --chown=gradle:gradle . /swissqr-api
WORKDIR /swissqr-api
RUN gradle --no-daemon distTar ${SWISSQR_VERSION:+-PswissqrVersion=$SWISSQR_VERSION}
WORKDIR /swissqr-api/build/distributions
RUN tar -xf ./swissqr-bin.tar

FROM eclipse-temurin:21-jre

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
