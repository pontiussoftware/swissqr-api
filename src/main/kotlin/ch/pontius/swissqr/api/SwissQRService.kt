package ch.pontius.swissqr.api

import ch.pontius.swissqr.api.handlers.API_KEY_HEADER
import ch.pontius.swissqr.api.handlers.API_KEY_PARAM
import ch.pontius.swissqr.api.handlers.qr.postGenerateStructuredQRCode
import ch.pontius.swissqr.api.handlers.qr.getGenerateUnstructuredQRCode
import ch.pontius.swissqr.api.handlers.qr.getGenerateStructuredQRCode
import ch.pontius.swissqr.api.handlers.qr.scanQRCode
import ch.pontius.swissqr.api.model.config.Config
import ch.pontius.swissqr.api.model.service.status.ErrorStatus
import ch.pontius.swissqr.api.model.service.status.ErrorStatusException
import ch.pontius.swissqr.api.utilities.KotlinxJsonMapper
import io.javalin.Javalin
import io.javalin.apibuilder.ApiBuilder.*
import io.javalin.http.Header
import io.javalin.openapi.OpenApiInfo
import io.javalin.openapi.plugin.DefinitionConfiguration
import io.javalin.openapi.plugin.OpenApiPlugin
import io.javalin.openapi.plugin.OpenApiPluginConfiguration
import io.javalin.openapi.plugin.SecurityComponentConfiguration
import io.javalin.openapi.plugin.swagger.SwaggerConfiguration
import io.javalin.openapi.plugin.swagger.SwaggerPlugin
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Paths
import java.security.MessageDigest

/** Pattern used to remove line breaks from values that are written to the log. */
private val LINE_BREAKS = Regex("[\\r\\n]+")

/** Prefix of a bearer token, as used in the Authorization header. */
private const val BEARER_PREFIX = "Bearer "

/**
 * Checks if the given token is one of the provided API keys. All keys are compared in constant time,
 * so that the duration of the check does not reveal how much of a token is correct.
 *
 * @param token The token to check.
 * @param keys The list of valid API keys.
 * @return True if token is valid, false otherwise.
 */
private fun isValidKey(token: String, keys: List<ByteArray>): Boolean {
    val bytes = token.toByteArray()
    return keys.fold(false) { valid, key -> MessageDigest.isEqual(key, bytes) || valid }
}

/**
 * Entry point for Swiss QR API Service.
 *
 * @author Ralph Gasser
 * @version 1.0.0
 */
fun main(args: Array<String>) {

    /* Load config file and start service. */
    val configPath = Paths.get(args.firstOrNull() ?: "./config.json")
    val config = Files.newBufferedReader(configPath).use { reader ->
        kotlinx.serialization.json.Json.decodeFromString(Config.serializer(), reader.readText())
    }

    /* Prepare Log4j logging facilities. */
    if (config.logConfig != null && Files.isRegularFile(config.logConfig)) {
        System.getProperties().setProperty("log4j.configurationFile", config.logConfig.toString())
    }

    /* API keys that are authorized to use this service. */
    val keys = config.keys.filter { it.isNotBlank() }.map { it.trim().toByteArray() }

    /* Important: Loggers must not be obtained before the Log4j configuration file has been set. */
    val requestLogger = LoggerFactory.getLogger("ch.pontius.swissqr.api.requests")

    Javalin.create { c ->
        /* Configure routes. */
        c.router.apiBuilder {
            path("api") {
                path("qr") {
                    path("simple") {
                        get("{type}") { getGenerateUnstructuredQRCode(it) }
                    }
                    path("structured") {
                        get("{type}") { getGenerateStructuredQRCode(it) }
                        post("{type}") { postGenerateStructuredQRCode(it) }
                    }
                    path("scan") {
                        post { scanQRCode(it) }
                    }
                }
            }
        }

        /* Enable CORS. The API is authenticated by API key and does not use cookies, hence any host is allowed but credentials are not. */
        c.bundledPlugins.enableCors { cors ->
            cors.addRule {
                it.anyHost()
            }
        }

        /* We use Kotlinx serialization for de-/serialization. */
        c.jsonMapper(KotlinxJsonMapper)

        /* Registers Open API plugin. */
        c.registerPlugin(OpenApiPlugin { openApiConfig: OpenApiPluginConfiguration ->
            openApiConfig
                .withDocumentationPath("/swagger-docs")
                .withDefinitionConfiguration { _: String, openApiDefinition: DefinitionConfiguration ->
                    openApiDefinition
                        .withInfo { openApiInfo: OpenApiInfo ->
                            openApiInfo
                                .title("Swiss QR Web Service")
                                .version("1.0.0")
                                .description("This is Open API web service that can be used to generate and read Swiss QR codes for invoices.\n\nUsage requires a valid API token!")
                                .contact("pontius software GmbH", "https://www.pontius.ch", "rg@pontius.ch")
                        }
                        .withSecurity { openApiSecurity: SecurityComponentConfiguration ->
                            openApiSecurity.withBearerAuth("bearerAuth")
                        }
                }
        })

        /* Registers Swagger Plugin. */
        c.registerPlugin(SwaggerPlugin { swaggerConfiguration: SwaggerConfiguration ->
            swaggerConfiguration.documentationPath = "/swagger-docs"
            swaggerConfiguration.uiPath = "/swagger-ui"
        })
    }.beforeMatched { ctx ->
        /* Tries to obtain the access token. */
        if (ctx.path().startsWith("/api/")) {
            val tokens = listOfNotNull(
                ctx.header(API_KEY_HEADER)?.removePrefix(BEARER_PREFIX),
                ctx.header(Header.AUTHORIZATION)?.takeIf { it.startsWith(BEARER_PREFIX, ignoreCase = true) }?.substring(BEARER_PREFIX.length),
                ctx.queryParam(API_KEY_PARAM)
            ).map { it.trim() }.filter { it.isNotEmpty() }
            if (tokens.isEmpty()) {
                throw ErrorStatusException(401, "API token is missing from request.")
            }
            if (tokens.none { isValidKey(it, keys) }) {
                throw ErrorStatusException(401, "API token is invalid.")
            }
        }
    }.before { ctx ->
        if (ctx.path().startsWith("/api/") && requestLogger.isDebugEnabled) {
            /* The API key is masked and line breaks are removed, so that parameters can neither leak the key nor forge log entries. */
            val params = ctx.queryParamMap().map { e -> if (e.key == API_KEY_PARAM) "${e.key}=***" else "${e.key}=${e.value}" }.joinToString().replace(LINE_BREAKS, " ")
            requestLogger.debug("API {} request to {} with params ({}) from {}", ctx.method(), ctx.path().replace(LINE_BREAKS, " "), params, ctx.req().remoteAddr)
        }
    }.exception(ErrorStatusException::class.java) { e, ctx ->
        ctx.status(e.status).json(ErrorStatus(e.status, e.description))
        requestLogger.warn("Request to {} failed with status {}: {}", ctx.path().replace(LINE_BREAKS, " "), e.status, e.description.replace(LINE_BREAKS, " "))
    }.exception(Exception::class.java) { e, ctx ->
        /* Details are logged (including stack trace) but not disclosed to the client. */
        ctx.status(500).json(ErrorStatus(500, "Internal server error."))
        requestLogger.error("Exception during handling of request to {}.", ctx.path().replace(LINE_BREAKS, " "), e)
    }.start(config.server.port)

    /* Wait for user to abort. */
    while (true) {
        Thread.sleep(1000)
    }
}