package com.yasinjahantigh.logarhythm.core.logging

object SharedLog {
    enum class Level { DEBUG, INFO, WARN, ERROR }

    fun interface Sink {
        fun log(level: Level, tag: String, message: String, throwable: Throwable?)
    }

    @Volatile
    var sink: Sink = Sink { level, tag, message, throwable ->
        if (level == Level.ERROR || level == Level.WARN) {
            System.err.println("[${level.name}/$tag] $message" + (throwable?.let { " | ${it.message}" } ?: ""))
        }
    }

    fun d(tag: String, message: String) = sink.log(Level.DEBUG, tag, message, null)
    fun i(tag: String, message: String) = sink.log(Level.INFO, tag, message, null)
    fun w(tag: String, message: String, throwable: Throwable? = null) =
        sink.log(Level.WARN, tag, message, throwable)
    fun e(tag: String, message: String, throwable: Throwable? = null) =
        sink.log(Level.ERROR, tag, message, throwable)
}
