package io.github.prefectatearth.midiconnection.gt1b.protocol

fun hex(s: String): ByteArray = s.split(" ").map { it.toInt(16).toByte() }.toByteArray()
