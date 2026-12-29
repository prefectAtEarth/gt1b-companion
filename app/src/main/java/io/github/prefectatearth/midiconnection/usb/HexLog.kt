package io.github.prefectatearth.midiconnection.usb

/** Formats the first [length] bytes like `F0 41 00`. */
fun ByteArray.toHex(length: Int = size): String = take(length).joinToString(" ") { "%02X".format(it) }
