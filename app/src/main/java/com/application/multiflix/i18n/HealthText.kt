package com.application.multiflix.i18n

/**
 * Source-health messages are saved with the language that was active when the check ran
 * (`SourceHealth.message` and `SourceConfig.lastKnownStatus`). Show them in the active app
 * language by mapping the known Portuguese and English templates in both directions. Any
 * other text (for example an exception detail) is returned unchanged.
 */
private val healthTemplates: List<Pair<String, String>> = listOf(
    // SourceHealthChecker
    "URL inválida." to "Invalid URL.",
    "DNS não encontrado para {x}." to "DNS not found for {x}.",
    "Tempo esgotado ao conectar à fonte." to "Timed out while connecting to the source.",
    "Certificado TLS inválido ou conexão segura recusada." to "Invalid TLS certificate or secure connection refused.",
    "Não foi possível conectar ao endereço." to "Could not connect to the address.",
    "Falha de rede: {x}." to "Network failure: {x}.",
    "Resposta inválida: {x}" to "Invalid response: {x}",
    "A página respondeu, mas não parece ser a fonte configurada (identidade não confirmada)." to
        "The page responded, but it does not look like the configured source (identity not confirmed).",
    "Fonte disponível." to "Source available.",
    "Redirecionamento sem destino (HTTP {x})." to "Redirect with no destination (HTTP {x}).",
    "Muitos redirecionamentos." to "Too many redirects.",
    "Redirecionamento inválido." to "Invalid redirect.",
    "Redirecionamento inesperado para {x}." to "Unexpected redirect to {x}.",
    "A fonte recusou o acesso (HTTP 403)." to "The source refused access (HTTP 403).",
    "Endereço não encontrado na fonte (HTTP 404)." to "Address not found on the source (HTTP 404).",
    "Limite de solicitações atingido (HTTP 429)." to "Request limit reached (HTTP 429).",
    "Erro no servidor da fonte (HTTP {x})." to "Source server error (HTTP {x}).",
    "Resposta inesperada da fonte (HTTP {x})." to "Unexpected response from the source (HTTP {x}).",
    "Sem resposta" to "No response",
    // MultiFlixSource / DefaultSourceRepository
    "A fonte redirecionou para outro endereço ({x}). Verifique a URL em Ajustes." to
        "The source redirected to another address ({x}). Check the URL in Settings.",
    "Página não encontrada na fonte (HTTP 404)." to "Page not found on the source (HTTP 404).",
    "A fonte limitou as solicitações (HTTP 429). Tente novamente mais tarde." to
        "The source rate-limited the requests (HTTP 429). Try again later.",
    "A fonte está com problemas (HTTP {x})." to "The source is having problems (HTTP {x}).",
    "A fonte devolveu uma resposta vazia." to "The source returned an empty response.",
    "Resposta inválida da fonte." to "Invalid response from the source.",
    "DNS não encontrado para o domínio da fonte. Verifique a ligação ou a URL em Ajustes." to
        "DNS not found for the source domain. Check the connection or the URL in Settings.",
    "Falha de TLS ao conectar à fonte. O certificado não foi aceito." to
        "TLS failure while connecting to the source. The certificate was not accepted.",
    "Não foi possível conectar à fonte." to "Could not connect to the source.",
    "Falha de rede ao acessar a fonte: {x}." to "Network failure while accessing the source: {x}.",
    "Falha ao acessar a fonte" to "Could not access the source",
    "Falha na verificação." to "Check failed.",
    // UiError / remote config
    "Configuração inválida." to "Invalid configuration.",
    "Falha na configuração remota." to "Remote configuration failed.",
    "A fonte respondeu com erro HTTP {x}." to "The source returned HTTP error {x}.",
    "A fonte mudou o formato da página." to "The source changed the page format.",
    "Falha ao acessar a fonte." to "Could not access the source.",
    "Sem conexão: o domínio da fonte não foi encontrado." to
        "No connection: the source domain was not found.",
    "Ocorreu um erro inesperado." to "An unexpected error occurred.",
    "Informe a URL da configuração remota." to "Enter the remote configuration URL.",
    "Configuração remota inválida." to "Invalid remote configuration."
)

private data class CompiledHealthTemplate(val from: Regex, val to: String)

private fun compileTemplate(template: String): Regex {
    val pattern = StringBuilder("^")
    var index = 0
    while (index < template.length) {
        if (template[index] == '{') {
            val end = template.indexOf('}', index)
            if (end > index) {
                pattern.append("(.+?)")
                index = end + 1
                continue
            }
        }
        pattern.append(Regex.escape(template[index].toString()))
        index++
    }
    pattern.append("$")
    return Regex(pattern.toString())
}

private fun renderTemplate(template: String, values: List<String>): String {
    val out = StringBuilder()
    var index = 0
    var valueIndex = 0
    while (index < template.length) {
        if (template[index] == '{') {
            val end = template.indexOf('}', index)
            if (end > index) {
                out.append(values.getOrElse(valueIndex) { "" })
                valueIndex++
                index = end + 1
                continue
            }
        }
        out.append(template[index])
        index++
    }
    return out.toString()
}

private val ptToEn: List<CompiledHealthTemplate> = healthTemplates.map { (pt, en) ->
    CompiledHealthTemplate(compileTemplate(pt), en)
}

private val enToPt: List<CompiledHealthTemplate> = healthTemplates.map { (pt, en) ->
    CompiledHealthTemplate(compileTemplate(en), pt)
}

private fun translateHealthMessage(message: String, toEnglish: Boolean): String {
    val table = if (toEnglish) ptToEn else enToPt
    for (entry in table) {
        val match = entry.from.matchEntire(message) ?: continue
        return renderTemplate(entry.to, match.groupValues.drop(1))
    }
    return message
}

/** Returns a saved health message in the active app language. */
fun localizeHealthMessage(message: String): String {
    val toEnglish = AppStrings.current() == AppLanguage.EN
    if (toEnglish) {
        if (message.startsWith("ERRO: ")) {
            return "ERROR: " + localizeHealthMessage(message.removePrefix("ERRO: "))
        }
    } else {
        if (message.startsWith("ERROR: ")) {
            return "ERRO: " + localizeHealthMessage(message.removePrefix("ERROR: "))
        }
    }
    return translateHealthMessage(message, toEnglish)
}

/**
 * Returns a saved profile status (`"STATUS: message"`, `"OK"`, or `"ERRO: message"`) in the
 * active app language.
 */
fun localizeLastStatus(status: String?): String {
    if (status == null) return ""
    if (status == "OK") return status
    if (status.startsWith("ERRO: ") || status.startsWith("ERROR: ")) return localizeHealthMessage(status)
    val separator = status.indexOf(": ")
    if (separator > 0) {
        val prefix = status.substring(0, separator)
        if (prefix.all { it in 'A'..'Z' || it == '_' }) {
            val message = status.substring(separator + 2)
            return "$prefix: ${translateHealthMessage(message, AppStrings.current() == AppLanguage.EN)}"
        }
    }
    return localizeHealthMessage(status)
}
