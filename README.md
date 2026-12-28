# Swiss QR API
[![Swiss QR CI](https://github.com/pontiussoftware/swissqr-api/actions/workflows/ci.yml/badge.svg)](https://github.com/pontiussoftware/swissqr-api/actions/workflows/ci.yml)
[![swagger-editor](https://img.shields.io/badge/open--API-in--editor-brightgreen.svg?style=flat&label=open-api-v3)](https://editor.swagger.io/?url=https://raw.githubusercontent.com/pontiussoftware/swissqr-api/master/docs/openapi-v3.json)

This is an Open API based RESTful service that generates and reads Swiss QR code payment slips. Currently, it offers the following functionality:

- Scan a Swiss QR Code payment slip from an image or a PDF and parse its content.
- Generate a Swiss QR code payment slip in PNG, PDF or SVG format.

The API is documented using the Open API standard, which - once the service is running - you find under ``/swagger-docs``. There is also a very simple UI under ``/swagger-ui``. 

## Building and running Swiss QR API
Swiss QR API runs on the JVM and was written in Kotlin. In order to build Swiss QR API you will require *Java JDK 21* or higher. The project comes with an integrated Gradle wrapper. Once you have checked out the source you can run it from within the project directory using ``./gradlew run`` or build it using ``./gradlew distTar`` or ``./gradlew distZip``.

## Configuration
The service is configured through a configuration file, through environment variables or a combination of both. The path to the configuration file is provided as program argument and defaults to ``./config.json`` (see example file in project directory). The file is optional. Values provided as environment variables take precedence over the values in the file.

| Config file                   | Environment variable            | Default | Description                                                                              |
|-------------------------------|---------------------------------|---------|------------------------------------------------------------------------------------------|
| ``keys``                      | ``SWISSQR_KEYS``                | -       | **Required.** API keys that are authorized to use the service (comma separated list in the environment variable). |
| ``server.port``               | ``SWISSQR_PORT``                | 8080    | Port used for serving HTTP requests.                                                     |
| ``server.sslKeyStore``        | ``SWISSQR_SSL_KEYSTORE``        | -       | Path to a key store (PKCS12 or JKS) with the server certificate. Enables HTTPS.          |
| ``server.sslKeysStorePassword`` | ``SWISSQR_SSL_KEYSTORE_PASSWORD`` | -   | Password of the key store.                                                               |
| ``server.sslPort``            | ``SWISSQR_SSL_PORT``            | 8443    | Port used for serving HTTPS requests.                                                    |
| ``server.sslEnforce``         | ``SWISSQR_SSL_ENFORCE``         | false   | If ``true``, requests are served via HTTPS only (requires a key store).                  |
| ``logConfig``                 | ``SWISSQR_LOG_CONFIG``          | -       | Path to a custom Log4j2 configuration file (XML).                                        |

**Important:** There is no default API key. The service refuses to start unless at least one API key has been configured. Use long, random keys, e.g., generated with ``openssl rand -hex 24``.

API keys are sent with every request, either in the ``X-API-Key`` header, as ``Authorization: Bearer <key>`` or as ``api_key`` query parameter. Since they are transmitted in clear text over HTTP, you should either configure a key store to serve HTTPS or run the service behind a reverse proxy that terminates TLS.

## Docker

Released versions are published as Docker image to the GitHub Container Registry. The image is configured through the environment variables listed above; at least ``SWISSQR_KEYS`` must be provided. Within the container, the service listens on port 8081 (HTTP) by default.

```
docker run -p 8081:8081 -e SWISSQR_KEYS=<your-api-key> ghcr.io/pontiussoftware/swissqr-api:latest
```

In order to serve HTTPS, mount a key store into the container and point the service to it:

```
docker run -p 8443:8443 \
  -v /path/to/keystore.p12:/data/keystore.p12:ro \
  -e SWISSQR_KEYS=<your-api-key> \
  -e SWISSQR_SSL_KEYSTORE=/data/keystore.p12 \
  -e SWISSQR_SSL_KEYSTORE_PASSWORD=<keystore-password> \
  -e SWISSQR_SSL_ENFORCE=true \
  ghcr.io/pontiussoftware/swissqr-api:latest
```

Alternatively, a configuration file can be mounted to ``/data/config.json``. Note that the image sets ``SWISSQR_PORT=8081``, which takes precedence over the port in the file. Request logs are written to ``/data/logs``.

The project also comes with the Dockerfile, in case you want to build the image yourself. You can do so from within the project directory using ```docker build --build-arg SWISSQR_VERSION=$(./gradlew -q printVersion) -t swissqr-api .```.

## Versioning and releases
The version of the service is not maintained in any file but derived from git: The tag ``vX.Y.Z`` ([semantic versioning](https://semver.org/)) is the only place a release version is set. A build of the tagged commit has the version ``X.Y.Z``, a build of any other commit a version of the form ``X.Y.Z-<n>-g<sha>`` (``n`` commits after ``vX.Y.Z``). ``./gradlew -q printVersion`` prints the version of the current checkout.

A release is made by tagging a commit on the default branch and pushing the tag, e.g., ``git tag v1.3.0 && git push origin v1.3.0``. The release workflow then publishes the distribution and the OpenAPI document as GitHub release and the Docker image to the GitHub Container Registry.

## Credits
Swiss QR API relies on a bunch of great open source-libraries. The ones I would like to mention here are:

- [SwissQRBill](https://github.com/manuelbl/SwissQRBill): A Java library to generate and decode Swiss QR bills.
- [Javalin](https://javalin.io/): A web server framework for Java and Kotlin.
- [BoofCV](https://boofcv.org/): An amazing computer vision framework for Java.

Thanks a lot to the great work of all people involved in these libraries (and of course all the others, that did not get a mention here)!