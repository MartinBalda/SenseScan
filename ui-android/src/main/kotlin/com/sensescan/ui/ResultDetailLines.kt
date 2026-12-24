package com.sensescan.ui

import android.content.res.Resources
import android.widget.LinearLayout
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.result.identityLineCountFor as coreIdentityLineCountFor
import com.sensescan.guidance.result.resultDetailLinesFor as coreResultDetailLinesFor
import com.sensescan.scanner.BarcodeFormatName

/** The core [com.sensescan.guidance.result.ResultDetailLines]: identity, lookup and rest, in screen order. */
internal typealias ResultDetailLines = com.sensescan.guidance.result.ResultDetailLines

/** [detailLinesFor] split into [ResultDetailLines]; see the core [coreResultDetailLinesFor]. */
internal fun resultDetailLinesFor(
    resources: Resources,
    content: ScannedContent,
    formatName: BarcodeFormatName?,
    opensIn: String? = null,
): ResultDetailLines = coreResultDetailLinesFor(resources.resultWording(), content, formatName?.toCore(), opensIn)

/** The Format line, plus the one line that carries the code; see the core [coreIdentityLineCountFor]. */
internal fun identityLineCountFor(content: ScannedContent): Int = coreIdentityLineCountFor(content)

/**
 * The three containers [ResultDetailLines] is shown in. The screen's layout puts the
 * personal-label buttons container between [lookup] and [rest], so TalkBack reads everything in
 * place with no traversal overrides.
 */
internal class ResultDetailViews(
    private val identity: LinearLayout,
    private val lookup: LinearLayout,
    private val rest: LinearLayout,
) {
    fun show(details: ResultDetailLines) {
        identity.setDetailLines(details.identity)
        lookup.setDetailLines(details.lookup)
        rest.setDetailLines(details.rest)
    }
}
