package com.application.multiflix.update

/** One change listed in the "what's new" popup, in both app languages. */
data class ChangelogItem(
    val pt: String,
    val en: String
)

/** Release notes of one app version. */
data class ReleaseNote(
    val versionCode: Int,
    val versionName: String,
    val items: List<ChangelogItem>
)

/**
 * Small, hand-written change log shown once after the app updates to a new version.
 * Keep the notes short and simple. Add the new version at the top on every release.
 */
object AppChangelog {
    val releases: List<ReleaseNote> = listOf(
        ReleaseNote(
            versionCode = 10206,
            versionName = "1.2.6",
            items = listOf(
                ChangelogItem(
                    "Corrigida a abertura de títulos recentes a partir do ecrã inicial da Google TV.",
                    "Fixed opening recently watched titles from the Google TV home screen."
                ),
                ChangelogItem(
                    "Se um canal não começar a tocar em 13 segundos, aparece um aviso para tentar de novo, escolher outro canal ou continuar esperando.",
                    "If a channel does not start playing within 13 seconds, a warning offers to try again, choose another channel or keep waiting."
                )
            )
        ),
        ReleaseNote(
            versionCode = 10205,
            versionName = "1.2.5",
            items = listOf(
                ChangelogItem(
                    "Correção da falha que podia fechar o app ao iniciar.",
                    "Fixed the crash that could close the app on startup."
                )
            )
        ),
        ReleaseNote(
            versionCode = 10204,
            versionName = "1.2.4",
            items = listOf(
                ChangelogItem(
                    "Correção de uma falha que podia fechar o app ao iniciar.",
                    "Fixed a crash that could close the app on startup."
                )
            )
        ),
        ReleaseNote(
            versionCode = 10203,
            versionName = "1.2.3",
            items = listOf(
                ChangelogItem(
                    "Seletor rápido de legendas e áudio: escolha direto na lista, incluindo Desligado.",
                    "Quick subtitle and audio picker: choose directly from the list, including Off."
                ),
                ChangelogItem(
                    "Segure Esquerda/Direita para avançar ou voltar 1 segundo de cada vez.",
                    "Hold Left/Right to seek 1 second at a time."
                ),
                ChangelogItem(
                    "O player abre as opções de legenda e áudio com OK.",
                    "The player opens subtitle and audio options with OK."
                ),
                ChangelogItem(
                    "Novidades do app aparecem uma vez após cada atualização.",
                    "What's new appears once after each app update."
                )
            )
        )
    )

    fun noteFor(versionCode: Int): ReleaseNote? = releases.firstOrNull { it.versionCode == versionCode }
}

internal enum class ChangelogAction { NONE, SAVE_ONLY, SHOW }

/**
 * Decides what to do with the release notes when the app starts.
 * - No stored version yet: a fresh install only saves the current version; an existing
 *   install that just updated (lastUpdateTime > firstInstallTime) shows the notes.
 * - Stored version lower than current: the app was updated -> save and show.
 * - Stored version higher than current: downgrade (for example a test build) -> save, no popup.
 */
internal fun changelogAction(
    lastSeenCode: Int,
    currentCode: Int,
    firstInstallTime: Long,
    lastUpdateTime: Long
): ChangelogAction = when {
    lastSeenCode <= 0 -> when {
        firstInstallTime > 0L && lastUpdateTime > firstInstallTime -> ChangelogAction.SHOW
        else -> ChangelogAction.SAVE_ONLY
    }
    lastSeenCode < currentCode -> ChangelogAction.SHOW
    lastSeenCode > currentCode -> ChangelogAction.SAVE_ONLY
    else -> ChangelogAction.NONE
}
