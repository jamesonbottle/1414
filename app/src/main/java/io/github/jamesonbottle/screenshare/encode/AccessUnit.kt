package io.github.jamesonbottle.screenshare.encode

// One whole picture, Annex B. randomAccess: a decoder can start here; parameter sets are then in front.
class AccessUnit(val ptsUs: Long, val data: ByteArray, val randomAccess: Boolean)
