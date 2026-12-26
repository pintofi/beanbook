package io.github.pintofi.beanbook.app.about

import io.github.pintofi.beanbook.app.opensPage
import io.github.pintofi.beanbook.app.BackLayers
import io.github.pintofi.beanbook.app.BackDrag
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.diagnostics.orLog
import io.github.pintofi.beanbook.app.ui.TonalButton
import io.github.pintofi.beanbook.app.ui.loadLicences
import io.github.pintofi.beanbook.app.ui.theme.readableMeasureCentred

/** Where the source lives. The repository is public; nothing here is fetched from it. */
private const val SOURCE_URL = "https://github.com/PintoFi/beanbook"

/** Where to write about the app. */
private const val CONTACT_EMAIL = "pintofinan@gmail.com"

/**
 * Who made this, what it is built on, and how a new version arrives.
 *
 * This was the Updates section until the self-updater was removed. With nothing left to
 * update, what remained was the screen every app has and this one did not: the identity of the
 * thing you are running. That matters more here than in most apps, because Beanbook is GPL
 * software handling your accounts — the licence entitles you to the source, so the source is a
 * button rather than a sentence, and the contact address is on screen so
 * a reply is not detective work.
 *
 * The address and the URL are on the buttons and nowhere else: printing them again underneath
 * as text said the same thing twice on a screen whose whole job is to be short.
 *
 * The Beancount and Fava versions come from `licences.json`, which `tools/licences.py`
 * generates from a built APK and CI checks for drift. A hand-written version number on an
 * About screen is a version number that stops being true.
 */
@Composable
internal fun AboutSection(
    onOpenLicences: () -> Unit,
    modifier: Modifier = Modifier,
    page: Pair<String, List<Feature>>? = newFeaturesPage(),
) {
    val context = LocalContext.current
    // The two introduction pages, shown in place of this page; Back or Done returns to it.
    var introduction by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var whatsNew by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // A replay of the new features page: it never reads or writes the record of the version shown.
    var newFeatures by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    if (newFeatures && page != null) {
        NewFeaturesScreen(
            version = page.first,
            features = page.second,
            onClose = { newFeatures = false },
            onOpen = { target ->
                newFeatures = false
                openFeatureTarget(context, target)
            },
        )
    }
    // The introduction lies over this page, which is composed beneath it only while Back is drawing it away.
    val tourDrag = remember { BackDrag() }
    val aboutPage: @Composable () -> Unit = {
        val version = remember {
            runCatching {
                val info = context.packageManager.getPackageInfo(context.packageName, 0)
                "${info.versionName} (build ${info.longVersionCode})"
            }.getOrDefault("unknown")
        }

        // Named from the same generated manifest the Licences screen reads, so the two cannot
        // disagree and neither can drift from what is actually bundled.
        val builtOn = remember {
            runCatching {
                val (_, components) = loadLicences(context)
                listOf("beancount", "fava")
                    .mapNotNull { name -> components.firstOrNull { it.name == name } }
                    .joinToString("  ·  ") { "${it.name.replaceFirstChar(Char::uppercase)} ${it.version}" }
                    .ifBlank { null }
            }.getOrNull()
        }

        fun open(uri: String) {
            orLog("open a link") { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }
        }

        Column(modifier = modifier.verticalScroll(rememberScrollState())) {
            io.github.pintofi.beanbook.app.ui.FolioPage(modifier = Modifier.readableMeasureCentred()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // The mark in the theme's own colours: it was fixed teal
                    // while the rest of the app wore the wallpaper's colour (device audit 2026-10-10).
                    io.github.pintofi.beanbook.app.ui.BeanbookMark(size = 112.dp)
                    Text(stringResource(R.string.beanbook), style = MaterialTheme.typography.headlineLargeEmphasized)
                    Text(
                        "$version  ·  ${EditionFacts.NAME} edition",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "Plain-text double-entry accounting, running Beancount and Fava on this " +
                            "device. Your ledger is a folder of text files you own.",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                }

                if (whatsNew) {
                    WhatsNewSheet(releases = remember { loadWhatsNew(context) }, onDismiss = { whatsNew = false })
                }
                io.github.pintofi.beanbook.app.ui.FolioGroup {
                    item {
                        io.github.pintofi.beanbook.app.ui.FolioRow(
                            title = stringResource(R.string.what_s_new),
                            detail = "Changes in each version",
                            icon = Icons.Filled.Info,
                            onClick = { whatsNew = true },
                            opens = true,
                        )
                    }
                    if (page != null) {
                        item {
                            io.github.pintofi.beanbook.app.ui.FolioRow(
                                title = stringResource(R.string.new_features_title,
                                    page.first.substringBeforeLast('.')),
                                detail = stringResource(R.string.new_features_row_detail),
                                icon = Icons.Filled.Star,
                                onClick = { newFeatures = true },
                                opens = true,
                            )
                        }
                    }
                    item {
                        io.github.pintofi.beanbook.app.ui.FolioRow(
                            title = stringResource(R.string.beancount_and_fava),
                            detail = "What they are and how Beanbook uses them",
                            icon = Icons.Filled.Info,
                            onClick = { introduction = true },
                            opens = true,
                        )
                    }
                    item {
                        io.github.pintofi.beanbook.app.ui.FolioRow(
                            title = stringResource(R.string.source),
                            detail = "The code on GitHub, in your browser",
                            // On a badge like every row beside it: the GitHub mark trailing
                            // on its own left this one row without the column of badges.
                            icon = androidx.compose.material.icons.Icons.Filled.Code,
                            onClick = { open(SOURCE_URL) },
                            describe = "Source code on GitHub, opens in your browser",
                            opens = true,
                        )
                    }
                    item {
                        io.github.pintofi.beanbook.app.ui.FolioRow(
                            title = stringResource(R.string.email),
                            detail = "Write to the author",
                            icon = Icons.Filled.MailOutline,
                            onClick = { open("mailto:$CONTACT_EMAIL") },
                            describe = "Email $CONTACT_EMAIL, opens your mail app",
                            opens = true,
                        )
                    }
                }

                // Only where the edition names support pages: never the Play edition.
                if (EditionFacts.SUPPORT_LINKS.isNotEmpty()) {
                    io.github.pintofi.beanbook.app.ui.FolioHeading("Support development")
                    io.github.pintofi.beanbook.app.ui.FolioGroup {
                        EditionFacts.SUPPORT_LINKS.forEach { link ->
                            item {
                                io.github.pintofi.beanbook.app.ui.FolioRow(
                                    title = link.name,
                                    detail = "Beanbook is free and stays free; tips are optional",
                                    icon = androidx.compose.ui.graphics.vector.ImageVector.vectorResource(link.icon),
                                    onClick = { open(link.url) },
                                    describe = "Support Beanbook on ${link.name}, opens in your browser",
                                    opens = true,
                                )
                            }
                        }
                    }
                }

                io.github.pintofi.beanbook.app.ui.FolioHeading("This app")
                io.github.pintofi.beanbook.app.ui.FolioGroup {
                    item { io.github.pintofi.beanbook.app.ui.FolioRow(
                        title = stringResource(R.string.author),
                        detail = "PintoFi",
                    ) }
                    item {
                        androidx.compose.foundation.layout.Box(Modifier.opensPage()) {
                            io.github.pintofi.beanbook.app.ui.FolioRow(
                                title = stringResource(R.string.licence),
                                detail = "GPL-2.0-only",
                                onClick = onOpenLicences,
                                describe = "Licence: GPL-2.0-only. Opens the full licence texts.",
                                opens = true,
                            )
                        }
                    }
                    builtOn?.let { item { io.github.pintofi.beanbook.app.ui.FolioRow(
                        title = stringResource(R.string.built_on),
                        detail = it,
                    ) } }
                }
                // Said plainly rather than left to the licence text (GPL-2.0, sections 11-12).
                io.github.pintofi.beanbook.app.ui.FolioNote(
                    "Beanbook comes with no warranty, as its GPL-2.0 licence states. Keep backups of your ledger.",
                )
            }
        }
    }
    BackLayers(tourDrag, introduction, false.takeIf { introduction }) { touring ->
        if (touring) {
            io.github.pintofi.beanbook.app.ui.onboarding.IntroductionView(
                onClose = { introduction = false },
                modifier = modifier,
            )
        } else {
            aboutPage()
        }
    }
}

