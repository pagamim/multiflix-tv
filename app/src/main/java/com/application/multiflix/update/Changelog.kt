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
            versionCode = 10216,
            versionName = "1.2.16",
            items = listOf(
                ChangelogItem(
                    "A verificação de atualizações ficou mais segura: um erro ao ler as notas de uma versão já não impede a atualização.",
                    "The update check is safer now: an error while reading a version's release notes can no longer block an update."
                )
            )
        ),
        ReleaseNote(
            versionCode = 10215,
            versionName = "1.2.15",
            items = listOf(
                ChangelogItem(
                    "Corrigido um erro ao verificar atualizações em algumas TVs; a verificação de atualizações voltou a funcionar.",
                    "Fixed an error when checking for updates on some TVs; checking for updates works again."
                )
            )
        ),
        ReleaseNote(
            versionCode = 10214,
            versionName = "1.2.14",
            items = listOf(
                ChangelogItem(
                    "A janela de atualização e as novidades agora seguem o idioma escolhido em Configurações, inclusive antes de instalar uma nova versão.",
                    "The update window and release notes now follow the language selected in Settings, including before installing a new version."
                ),
                ChangelogItem(
                    "Séries sem lista de episódios ou abertas pelos episódios recentes agora carregam os episódios e abrem a reprodução corretamente; o botão mostra Assistir.",
                    "Series without an episode list or opened from recent episodes now load the episodes and open playback correctly; the button shows Watch."
                )
            )
        ),
        ReleaseNote(
            versionCode = 10213,
            versionName = "1.2.13",
            items = listOf(
                ChangelogItem(
                    "No ecrã inicial, o slideshow mostra a imagem completa de cada destaque, sem cortes, sobre um fundo desfocado da mesma imagem.",
                    "On Home, the slideshow shows the complete artwork for each highlight, uncropped, over a blurred copy of the same image."
                )
            )
        ),
        ReleaseNote(
            versionCode = 10212,
            versionName = "1.2.12",
            items = listOf(
                ChangelogItem(
                    "TV em Directo renovada: Portugal, Brasil e Desporto com bandeiras e ícone de futebol, canais brasileiros com EPG e lista de jogos e canais de desporto atualizada.",
                    "Refreshed Live TV: Portugal, Brazil and Sports with flag and soccer-ball icons, Brazilian channels with EPG, and an updated sports matches and channels list."
                ),
                ChangelogItem(
                    "Novo player integrado na TV em Directo com controlos pelo comando, arranque automático, troca de Link/Servidor sem sair do canal e escolha entre vários servidores.",
                    "New Live TV embedded player with remote controls, auto-start, switching Link/Server without leaving the channel, and a choice of several servers."
                ),
                ChangelogItem(
                    "No ecrã inicial, Assistir numa série abre o menu normal de episódios; os filmes continuam a abrir diretamente. O slideshow ocupa agora todo o ecrã.",
                    "On Home, Watch on a series opens the normal episode menu; movies still play directly. The slideshow now fills the whole screen."
                )
            )
        ),
        ReleaseNote(
            versionCode = 10210,
            versionName = "1.2.10",
            items = listOf(
                ChangelogItem(
                    "Novo Suporte nas Configurações: peça ajuda com um e-mail de contacto ou envie feedback sem e-mail; a mensagem chega à equipa MultiFlix.",
                    "New Support section in Settings: request help with a contact email or send feedback without email; the message reaches the MultiFlix team."
                ),
                ChangelogItem(
                    "Pular abertura automático: o app procura os dados da abertura no IntroDB e guarda o intervalo no aparelho. Quando a abertura está ativa, Pular abertura aparece nas opções e no botão do player.",
                    "Automatic Skip intro: the app looks up intro data on IntroDB and saves the range on the device. While the intro is active, Skip intro appears in the options and player button."
                ),
                ChangelogItem(
                    "Barra de tempo única no player: Cima abre a barra; Esquerda/Direita movem a pré-visualização sem pausar a reprodução; OK confirma e Voltar cancela.",
                    "Single player timeline: Up opens the timeline; Left/Right move the preview without pausing playback; OK confirms and Back cancels."
                ),
                ChangelogItem(
                    "Segurar Esquerda/Direita acelera a procura com o controlo remoto físico; menus e cartões ficam visíveis ao navegar e as etiquetas de áudio e legendas seguem o idioma do app.",
                    "Holding Left/Right accelerates seeking with the physical remote; menus and cards stay visible while navigating and audio/subtitle labels follow the app language."
                )
            )
        ),
        ReleaseNote(
            versionCode = 10209,
            versionName = "1.2.9",
            items = listOf(
                ChangelogItem(
                    "Navegação com foco circular: Esquerda no primeiro item vai para o último e Direita no último vai para o primeiro, em todos os menus, linhas e controlos do player.",
                    "Focus wrap in menus: Left on the first item goes to the last and Right on the last goes to the first, in every menu, row and player control."
                ),
                ChangelogItem(
                    "O app verifica atualizações a cada hora. Se houver uma nova versão, aparece uma janela obrigatória com a versão e as novidades; se estiver a ver algo, a janela espera que a reprodução termine.",
                    "The app checks for updates every hour. If a new version is available, a mandatory popup shows the version and changelog; if you are watching something, it waits until playback ends."
                ),
                ChangelogItem(
                    "Os controlos manuais de Pular abertura foram removidos desta versão de produção.",
                    "The manual Skip intro controls were removed from this production release."
                )
            )
        ),
        ReleaseNote(
            versionCode = 10208,
            versionName = "1.2.8",
            items = listOf(
                ChangelogItem(
                    "Nova opção Pular abertura: marque o início e o fim da abertura nas opções do player e depois salte diretamente para o fim. O intervalo fica guardado no aparelho.",
                    "New Skip intro option: mark the intro start and end in the player options, then jump straight to the end. The segment is saved on the device."
                ),
                ChangelogItem(
                    "Funciona nos canais do player integrado e no player nativo; quando a abertura está ativa, Pular abertura aparece primeiro nas opções.",
                    "Works on source-player channels and the native player; while the intro is active, Skip intro appears first in the options."
                )
            )
        ),
        ReleaseNote(
            versionCode = 10207,
            versionName = "1.2.7",
            items = listOf(
                ChangelogItem(
                    "A fonte muda de endereço automaticamente quando o domínio antigo redireciona para um novo. A nova URL fica guardada sem mensagens no ecrã.",
                    "The source address now switches automatically when the old domain redirects to a new one. The new URL is saved with no message on screen."
                ),
                ChangelogItem(
                    "Barra de tempo no player: Cima abre a barra, cada toque anda 5 segundos e segurar acelera. OK confirma, Voltar cancela e Cima de novo vai ao início ou ao fim.",
                    "Player timeline: Up opens the timeline, each tap moves 5 seconds and holding accelerates. OK confirms, Back cancels and Up again goes to the beginning or the end."
                ),
                ChangelogItem(
                    "A lista de legendas e áudio agora acompanha o item selecionado.",
                    "The subtitle and audio list now follows the selected item."
                ),
                ChangelogItem(
                    "O APK de cada versão usa agora o nome fixo multiflix-tv.apk.",
                    "Each release APK now uses the fixed name multiflix-tv.apk."
                )
            )
        ),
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
