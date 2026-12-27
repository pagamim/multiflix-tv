package com.application.multiflix.data.source

open class SourceException(message: String, cause: Throwable? = null) : Exception(message, cause)

class SourceHttpException(val code: Int, message: String) : SourceException(message)

class SourceParseException(message: String) : SourceException(message)

class RemoteConfigException(message: String, cause: Throwable? = null) : Exception(message, cause)
