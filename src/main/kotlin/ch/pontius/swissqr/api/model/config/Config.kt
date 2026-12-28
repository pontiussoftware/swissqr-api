package ch.pontius.swissqr.api.model.config

import ch.pontius.swissqr.api.utilities.serializers.PathSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Represents the configuration of the Swiss QR Service. It is read from a (optional) configuration file,
 * every value of which can be overridden by an environment variable (see [Config.load]).
 *
 * @author Ralph Gasser
 * @version 1.2.0
 */
@Serializable
data class Config(
    /** [ServerConfig] reference. */
    val server: ServerConfig = ServerConfig(),

    /** List of API keys that are authorized to use this service. */
    val keys: List<String> = emptyList(),

    /** Path to a custom Log4j2 config file (XML). Defaults to null! */
    @Serializable(with = PathSerializer::class)
    val logConfig: Path? = null
) {
    companion object {
        /** Environment variable: Port used for serving HTTP requests. */
        const val ENV_PORT = "SWISSQR_PORT"

        /** Environment variable: Port used for serving HTTPS requests. */
        const val ENV_SSL_PORT = "SWISSQR_SSL_PORT"

        /** Environment variable: Path to the key store file (enables HTTPS). */
        const val ENV_SSL_KEYSTORE = "SWISSQR_SSL_KEYSTORE"

        /** Environment variable: Password of the key store. */
        const val ENV_SSL_KEYSTORE_PASSWORD = "SWISSQR_SSL_KEYSTORE_PASSWORD"

        /** Environment variable: Flag indicating whether requests are served via HTTPS only (true or false). */
        const val ENV_SSL_ENFORCE = "SWISSQR_SSL_ENFORCE"

        /** Environment variable: Comma separated list of API keys that are authorized to use this service. */
        const val ENV_KEYS = "SWISSQR_KEYS"

        /** Environment variable: Path to a custom Log4j2 config file (XML). */
        const val ENV_LOG_CONFIG = "SWISSQR_LOG_CONFIG"

        /**
         * Loads the [Config] from the file under the given [Path], if it exists, and applies the values provided
         * as environment variables. Environment variables take precedence over the values in the file.
         *
         * @param path [Path] to the configuration file. The file is optional.
         * @param env The environment variables to use. Defaults to the environment of the process.
         * @return The resulting [Config]
         * @throws IllegalArgumentException If the file or a variable contains an invalid value.
         */
        fun load(path: Path, env: Map<String, String> = System.getenv()): Config {
            val file = if (Files.isRegularFile(path)) {
                Files.newBufferedReader(path).use { reader -> Json.decodeFromString(serializer(), reader.readText()) }
            } else {
                Config()
            }

            /* Blank variables are treated as if they were not set. */
            fun value(name: String): String? = env[name]?.trim()?.takeIf { it.isNotEmpty() }
            fun port(name: String): Int? = value(name)?.let {
                it.toIntOrNull() ?: throw IllegalArgumentException("Environment variable $name must be a port number but is '$it'.")
            }
            fun flag(name: String): Boolean? = value(name)?.let {
                it.lowercase().toBooleanStrictOrNull() ?: throw IllegalArgumentException("Environment variable $name must be 'true' or 'false' but is '$it'.")
            }

            return file.copy(
                server = file.server.copy(
                    port = port(ENV_PORT) ?: file.server.port,
                    sslPort = port(ENV_SSL_PORT) ?: file.server.sslPort,
                    sslKeyStore = value(ENV_SSL_KEYSTORE)?.let { Paths.get(it) } ?: file.server.sslKeyStore,
                    sslKeysStorePassword = value(ENV_SSL_KEYSTORE_PASSWORD) ?: file.server.sslKeysStorePassword,
                    sslEnforce = flag(ENV_SSL_ENFORCE) ?: file.server.sslEnforce
                ),
                keys = value(ENV_KEYS)?.split(',') ?: file.keys,
                logConfig = value(ENV_LOG_CONFIG)?.let { Paths.get(it) } ?: file.logConfig
            ).normalized()
        }
    }

    /**
     * Returns a copy of this [Config] with all API keys trimmed and blank keys removed.
     */
    private fun normalized(): Config = this.copy(keys = this.keys.map { it.trim() }.filter { it.isNotEmpty() })

    /**
     * Validates this [Config].
     *
     * @throws IllegalArgumentException If this [Config] cannot be used to start the service.
     */
    fun validate() {
        require(this.keys.isNotEmpty()) {
            "No API key configured. Provide at least one key, either in the configuration file ('keys') or through the environment variable $ENV_KEYS."
        }
        require(this.logConfig == null || Files.isRegularFile(this.logConfig)) { "Log4j2 configuration file ${this.logConfig} does not exist." }
        require(this.server.port in 1..65535) { "HTTP port ${this.server.port} is not a valid port number." }
        if (this.server.sslKeyStore != null) {
            require(this.server.sslPort in 1..65535) { "HTTPS port ${this.server.sslPort} is not a valid port number." }
            require(this.server.sslEnforce || this.server.sslPort != this.server.port) { "HTTP and HTTPS cannot be served on the same port (${this.server.port})." }
            require(Files.isRegularFile(this.server.sslKeyStore)) { "Key store ${this.server.sslKeyStore} does not exist." }
        } else {
            require(!this.server.sslEnforce) { "HTTPS is enforced but no key store has been configured." }
        }
    }
}