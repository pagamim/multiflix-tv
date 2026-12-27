package com.application.multiflix.core

import com.application.multiflix.i18n.l
import com.application.multiflix.data.source.ConfigValidationException
import com.application.multiflix.data.source.RemoteConfigException
import com.application.multiflix.data.source.SourceException
import com.application.multiflix.data.source.SourceHttpException
import com.application.multiflix.data.source.SourceParseException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

fun Throwable.userMessage(): String = when (this) {
    is ConfigValidationException -> message ?: l("Configuração inválida.", "Invalid configuration.")
    is RemoteConfigException -> message ?: l("Falha na configuração remota.", "Remote configuration failed.")
    is SourceHttpException -> message ?: l("A fonte respondeu com erro HTTP $code.", "The source returned HTTP error $code.")
    is SourceParseException -> message ?: l("A fonte mudou o formato da página.", "The source changed the page format.")
    is SourceException -> message ?: l("Falha ao acessar a fonte.", "Could not access the source.")
    is UnknownHostException -> l("Sem conexão: o domínio da fonte não foi encontrado.", "No connection: the source domain was not found.")
    is SocketTimeoutException -> l("Tempo esgotado ao conectar à fonte.", "Timed out while connecting to the source.")
    is IOException -> l("Falha de rede. Verifique a ligação e tente de novo.", "Network failure. Check the connection and try again.")
    else -> message?.takeIf { it.isNotBlank() } ?: l("Ocorreu um erro inesperado.", "An unexpected error occurred.")
}
