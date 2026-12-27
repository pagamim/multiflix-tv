package com.application.multiflix.data.source

import com.application.multiflix.i18n.l
import com.application.multiflix.domain.model.SourceBundle
import com.application.multiflix.domain.model.SourceConfig
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.time.Instant

class ConfigValidationException(val errors: List<String>) :
    Exception(errors.joinToString(separator = " ")) {
    constructor(message: String) : this(listOf(message))
}

/**
 * Validates and normalizes source configuration. Production rules are HTTPS-only,
 * hostname-based (no raw IP literals, no localhost), with no redirects or userinfo.
 * `allowLocalHosts` exists only for local MockWebServer unit tests.
 */
object SourceConfigValidator {
    const val MAX_JSON_BYTES = 256 * 1024
    const val MAX_SOURCES = 20
    const val MAX_ALTERNATES = 12
    const val CONFIG_VERSION = 1

    private val idRegex = Regex("^[a-z0-9][a-z0-9-]{1,31}$")
    private val ipv4Regex = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

    fun normalizeBaseUrl(raw: String, allowLocalHosts: Boolean = false): String {
        val value = raw.trim()
        if (value.isEmpty()) throw ConfigValidationException(l("A URL principal não pode ficar vazia.", "The main URL cannot be empty."))
        if (value.length > 2048) throw ConfigValidationException(l("A URL é longa demais.", "The URL is too long."))
        val parsed = value.toHttpUrlOrNull()
            ?: throw ConfigValidationException(l("URL inválida. Use um endereço completo, por exemplo https://www.exemplo.com/.", "Invalid URL. Use a full address, for example https://www.example.com/."))
        if (parsed.scheme != "https" && !(allowLocalHosts && parsed.scheme == "http")) {
            throw ConfigValidationException(l("Use somente HTTPS. HTTP sem TLS não é permitido.", "Use HTTPS only. HTTP without TLS is not allowed."))
        }
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) {
            throw ConfigValidationException(l("A URL não pode conter usuário ou senha.", "The URL cannot contain a user or password."))
        }
        if (parsed.query != null || parsed.fragment != null) {
            throw ConfigValidationException(l("A URL principal não pode conter consulta (?) ou fragmento (#).", "The main URL cannot contain a query (?) or fragment (#)."))
        }
        validateHost(parsed.host, allowLocalHosts)
        val port = when {
            parsed.scheme == "https" && parsed.port == 443 -> ""
            parsed.scheme == "http" && parsed.port == 80 -> ""
            else -> ":${parsed.port}"
        }
        var path = parsed.encodedPath.ifEmpty { "/" }
        if (!path.endsWith("/")) path = "$path/"
        return "${parsed.scheme}://${parsed.host}$port$path"
    }

    fun validateRemoteUrl(raw: String, allowLocalHosts: Boolean = false): String {
        val value = raw.trim()
        if (value.isEmpty()) throw ConfigValidationException(l("Informe a URL da configuração remota.", "Enter the remote configuration URL."))
        if (value.length > 2048) throw ConfigValidationException(l("A URL remota é longa demais.", "The remote URL is too long."))
        val parsed = value.toHttpUrlOrNull()
            ?: throw ConfigValidationException(l("URL remota inválida.", "Invalid remote URL."))
        if (parsed.scheme != "https" && !(allowLocalHosts && parsed.scheme == "http")) {
            throw ConfigValidationException(l("A configuração remota deve usar HTTPS.", "The remote configuration must use HTTPS."))
        }
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) {
            throw ConfigValidationException(l("A URL remota não pode conter usuário ou senha.", "The remote URL cannot contain a user or password."))
        }
        if (parsed.fragment != null) {
            throw ConfigValidationException(l("A URL remota não pode conter fragmento (#).", "The remote URL cannot contain a fragment (#)."))
        }
        validateHost(parsed.host, allowLocalHosts)
        return parsed.toString()
    }

    private fun validateHost(host: String, allowLocalHosts: Boolean) {
        if (allowLocalHosts) {
            if (host.isBlank()) throw ConfigValidationException(l("Host inválido.", "Invalid host."))
            return
        }
        val lower = host.lowercase()
        if (lower == "localhost" || lower.endsWith(".local") || lower.endsWith(".internal")) {
            throw ConfigValidationException(l("Use um nome de domínio público, não um host local.", "Use a public domain name, not a local host."))
        }
        if (ipv4Regex.matches(lower) || lower.contains(":") || lower.startsWith("[")) {
            throw ConfigValidationException(l("Use um nome de domínio, não um endereço IP.", "Use a domain name, not an IP address."))
        }
        if (!lower.contains('.')) {
            throw ConfigValidationException(l("O domínio deve ser completo, por exemplo www.exemplo.com.", "The domain must be complete, for example www.example.com."))
        }
    }

    fun validate(bundle: SourceBundle, allowLocalHosts: Boolean = false): List<String> {
        val errors = mutableListOf<String>()
        if (bundle.configVersion != CONFIG_VERSION) {
            errors += l("Versão de configuração não suportada (${bundle.configVersion}). Use a versão $CONFIG_VERSION.", "Unsupported configuration version (${bundle.configVersion}). Use version $CONFIG_VERSION.")
        }
        if (bundle.sources.isEmpty()) errors += l("A configuração precisa de pelo menos uma fonte.", "The configuration needs at least one source.")
        if (bundle.sources.size > MAX_SOURCES) errors += l("Limite de $MAX_SOURCES fontes excedido.", "Limit of $MAX_SOURCES sources exceeded.")

        val ids = mutableSetOf<String>()
        bundle.sources.forEachIndexed { index, source ->
            val label = l("Fonte ${index + 1}", "Source ${index + 1}")
            val id = source.id.trim()
            if (!idRegex.matches(id)) errors += l("$label: id inválido (use letras minúsculas, números e hífen, 2 a 32 caracteres).", "$label: invalid id (use lowercase letters, numbers and hyphen, 2 to 32 characters).")
            if (!ids.add(id)) errors += l("$label: id duplicado ($id).", "$label: duplicate id ($id).")
            if (source.name.isBlank()) errors += l("$label: o nome não pode ficar vazio.", "$label: the name cannot be empty.")
            if (source.name.length > 80) errors += l("$label: o nome é longo demais.", "$label: the name is too long.")
            runCatching { normalizeBaseUrl(source.baseUrl, allowLocalHosts) }
                .onFailure { errors += "$label: ${it.message}" }
            if (source.alternateBaseUrls.size > MAX_ALTERNATES) {
                errors += l("$label: limite de $MAX_ALTERNATES URLs alternativas excedido.", "$label: limit of $MAX_ALTERNATES alternate URLs exceeded.")
            }
            val seen = mutableSetOf<String>()
            val primary = runCatching { normalizeBaseUrl(source.baseUrl, allowLocalHosts) }.getOrNull()
            source.alternateBaseUrls.forEach { alt ->
                runCatching { normalizeBaseUrl(alt, allowLocalHosts) }
                    .onSuccess { normalized ->
                        if (normalized == primary) errors += l("$label: a URL alternativa repete a principal.", "$label: the alternate URL repeats the main one.")
                        if (!seen.add(normalized)) errors += l("$label: URL alternativa duplicada ($normalized).", "$label: duplicate alternate URL ($normalized).")
                    }
                    .onFailure { errors += l("$label: URL alternativa inválida: ${it.message}", "$label: invalid alternate URL: ${it.message}") }
            }
            if (source.requestTimeoutSeconds !in 5..60) errors += l("$label: timeout deve ficar entre 5 e 60 segundos.", "$label: timeout must be between 5 and 60 seconds.")
            if (source.cacheDurationMinutes !in 1..1440) errors += l("$label: cache deve ficar entre 1 e 1440 minutos.", "$label: cache must be between 1 and 1440 minutes.")
            if (source.identityMarkers.isEmpty() || source.identityMarkers.any { it.isBlank() }) {
                errors += l("$label: informe ao menos um marcador de identidade do site.", "$label: enter at least one site identity marker.")
            }
            if (source.identityMarkers.any { it.length > 60 }) errors += l("$label: marcador de identidade longo demais.", "$label: identity marker is too long.")
        }

        if (bundle.activeSource !in ids) {
            errors += l("A fonte ativa '${bundle.activeSource}' não existe na lista.", "The active source '${bundle.activeSource}' is not in the list.")
        }
        val active = bundle.sources.firstOrNull { it.id.trim() == bundle.activeSource }
        if (active != null && !active.enabled) {
            errors += l("A fonte ativa precisa estar habilitada.", "The active source must be enabled.")
        }
        if (bundle.sources.isNotEmpty() && bundle.sources.none { it.enabled }) {
            errors += l("Habilite pelo menos uma fonte.", "Enable at least one source.")
        }
        return errors
    }

    fun normalize(bundle: SourceBundle, allowLocalHosts: Boolean = false): SourceBundle {
        val normalizedSources = bundle.sources.mapIndexed { index, source ->
            val primary = normalizeBaseUrl(source.baseUrl, allowLocalHosts)
            val alternatives = source.alternateBaseUrls
                .map { normalizeBaseUrl(it, allowLocalHosts) }
                .filterNot { it == primary }
                .distinct()
                .take(MAX_ALTERNATES)
            source.copy(
                id = source.id.trim().lowercase(),
                name = source.name.trim().take(80),
                baseUrl = primary,
                alternateBaseUrls = alternatives,
                priority = index,
                requestTimeoutSeconds = source.requestTimeoutSeconds.coerceIn(5, 60),
                cacheDurationMinutes = source.cacheDurationMinutes.coerceIn(1, 1440),
                identityMarkers = source.identityMarkers.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
            )
        }
        return bundle.copy(
            configVersion = CONFIG_VERSION,
            updatedAt = Instant.now().toString(),
            activeSource = bundle.activeSource.trim(),
            sources = normalizedSources
        )
    }

    fun decodeAndValidateJson(jsonText: String, allowLocalHosts: Boolean = false): SourceBundle {
        val size = jsonText.toByteArray(Charsets.UTF_8).size
        if (size > MAX_JSON_BYTES) {
            throw ConfigValidationException(l("O JSON é grande demais (limite de ${MAX_JSON_BYTES / 1024} KB).", "The JSON is too large (limit of ${MAX_JSON_BYTES / 1024} KB)."))
        }
        val root = try {
            JsonCodec.json.parseToJsonElement(jsonText) as? JsonObject
                ?: throw ConfigValidationException(l("O JSON precisa ser um objeto.", "The JSON must be an object."))
        } catch (e: SerializationException) {
            throw ConfigValidationException(l("JSON inválido: ${e.message ?: "não foi possível ler o conteúdo."}", "Invalid JSON: ${e.message ?: "could not read the content."}"))
        }
        val missing = listOf("configVersion", "activeSource", "sources").filterNot { it in root.keys }
        if (missing.isNotEmpty()) {
            throw ConfigValidationException(l("Campos obrigatórios ausentes: ${missing.joinToString()}.", "Missing required fields: ${missing.joinToString()}."))
        }
        root["sources"]?.let { element ->
            if (element is JsonArray) {
                element.forEachIndexed { index, item ->
                    val obj = item as? JsonObject
                        ?: throw ConfigValidationException(l("Fonte ${index + 1}: entrada inválida.", "Source ${index + 1}: invalid entry."))
                    val required = listOf("id", "name", "baseUrl")
                    val absent = required.filterNot { it in obj.keys }
                    if (absent.isNotEmpty()) {
                        throw ConfigValidationException(l("Fonte ${index + 1}: campos ausentes: ${absent.joinToString()}.", "Source ${index + 1}: missing fields: ${absent.joinToString()}."))
                    }
                }
            }
        }
        val bundle = try {
            JsonCodec.json.decodeFromJsonElement<SourceBundle>(root)
        } catch (e: SerializationException) {
            throw ConfigValidationException(l("JSON inválido: ${e.message ?: "estrutura inesperada."}", "Invalid JSON: ${e.message ?: "unexpected structure."}"))
        } catch (e: IllegalArgumentException) {
            throw ConfigValidationException(l("JSON inválido: ${e.message ?: "estrutura inesperada."}", "Invalid JSON: ${e.message ?: "unexpected structure."}"))
        }
        val errors = validate(bundle, allowLocalHosts)
        if (errors.isNotEmpty()) throw ConfigValidationException(errors)
        return normalize(bundle, allowLocalHosts)
    }

    fun defaultProfile(id: String = "principal", name: String = l("Fonte principal", "Main source")): SourceConfig =
        SourceConfig(id = id, name = name)
}
