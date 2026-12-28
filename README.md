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

## Dockerfile

The project also comes with a Dockerfile, which can be used instead. You can build the Docker image from within the project directory using ```docker build .``` and run it using ```docker run -p 8081:8081 <image-id>```. Again, make sure you adjust the ``config.json`` file to your needs.

## Credits
Swiss QR API relies on a bunch of great open source-libraries. The ones I would like to mention here are:

- [SwissQRBill](https://github.com/manuelbl/SwissQRBill): A Java library to generate and decode Swiss QR bills.
- [Javalin](https://javalin.io/): A web server framework for Java and Kotlin.
- [BoofCV](https://boofcv.org/): An amazing computer vision framework for Java.

Thanks a lot to the great work of all people involved in these libraries (and of course all the others, that did not get a mention here)!