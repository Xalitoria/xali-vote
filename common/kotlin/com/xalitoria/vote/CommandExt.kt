package com.xalitoria.vote

/** Replaces `{player}` placeholders in this command template with [name]. */
fun String.withPlayer(name: String): String = replace("{player}", name)
