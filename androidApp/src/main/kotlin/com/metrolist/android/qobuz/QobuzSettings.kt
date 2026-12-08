package com.metrolist.android.qobuz

enum class QobuzAudioQuality {
    AAC_320,
    CD_QUALITY,
    HI_RES_LOSSLESS,
}

enum class QobuzBackend {
    MONOKENNY,
    JUMO,
    SQUID,
    TRYPT,
}

fun QobuzBackend.toResolverBackend(): QobuzAudioProvider.ResolverBackend =
    when (this) {
        QobuzBackend.MONOKENNY -> QobuzAudioProvider.ResolverBackend.MONOKENNY
        QobuzBackend.JUMO -> QobuzAudioProvider.ResolverBackend.JUMO
        QobuzBackend.SQUID -> QobuzAudioProvider.ResolverBackend.SQUID
        QobuzBackend.TRYPT -> QobuzAudioProvider.ResolverBackend.TRYPT
    }
