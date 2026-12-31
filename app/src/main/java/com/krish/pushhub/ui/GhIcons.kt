package com.krish.pushhub.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.krish.pushhub.data.ItemState
import com.krish.pushhub.data.WorkItem

/** Small stroke icons for issues and pull requests, drawn from path data so no extra icon library is needed. */
object GhIcons {
    private fun ring(cx: Float, cy: Float, r: Float): String =
        "M${cx - r},$cy a$r,$r 0 1,0 ${2 * r},0 a$r,$r 0 1,0 ${-2 * r},0"

    private fun lines(name: String, vararg d: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            d.forEach {
                addPath(
                    addPathNodes(it),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 1.8f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    private fun dot(cx: Float, cy: Float, r: Float): String = ring(cx, cy, r) + " Z"

    val IssueOpen: ImageVector = ImageVector.Builder("issueOpen", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            addPathNodes(ring(12f, 12f, 9f)),
            stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
        )
        addPath(addPathNodes(dot(12f, 12f, 1.8f)), fill = SolidColor(Color.Black))
    }.build()

    val IssueClosed: ImageVector = lines("issueClosed", ring(12f, 12f, 9f), "M8,12.5 L11,15.5 L16,9")

    val IssueSkipped: ImageVector = lines("issueSkipped", ring(12f, 12f, 9f), "M8.5,15.5 L15.5,8.5")

    val PullRequest: ImageVector = lines(
        "pullRequest",
        ring(6f, 6f, 2f), ring(6f, 18f, 2f), ring(18f, 18f, 2f),
        "M6,8 V16", "M18,16 V10 a4,4 0 0,0 -4,-4 H11", "M13,3.5 L10.5,6 L13,8.5",
    )

    val PullClosed: ImageVector = lines(
        "pullClosed",
        ring(6f, 6f, 2f), ring(6f, 18f, 2f), ring(18f, 18f, 2f),
        "M6,8 V16", "M18,16 V11", "M15.5,6.5 L20.5,11.5", "M20.5,6.5 L15.5,11.5",
    )

    val Merged: ImageVector = lines(
        "merged",
        ring(6f, 6f, 2f), ring(6f, 18f, 2f), ring(16f, 13f, 2f),
        "M6,8 V16", "M8,6 H11 Q16,6 16,11",
    )

    val Branch: ImageVector = lines(
        "branch",
        ring(6f, 5.5f, 2f), ring(6f, 18.5f, 2f), ring(18f, 8f, 2f),
        "M6,7.5 V16.5", "M18,10 V11 a4,4 0 0,1 -4,4 H10 a4,4 0 0,0 -4,3",
    )
}

@Composable
fun ItemStateIcon(item: WorkItem, size: Dp = 20.dp, modifier: Modifier = Modifier) {
    val colors = LocalStateColors.current
    val vector = if (item.isPr) {
        when (item.state) {
            ItemState.MERGED -> GhIcons.Merged
            ItemState.CLOSED -> GhIcons.PullClosed
            else -> GhIcons.PullRequest
        }
    } else {
        when (item.state) {
            ItemState.OPEN -> GhIcons.IssueOpen
            ItemState.NOT_PLANNED -> GhIcons.IssueSkipped
            else -> GhIcons.IssueClosed
        }
    }
    // A closed issue is purple on github.com (it was completed); closed pull requests are red.
    val tint = if (!item.isPr && item.state == ItemState.CLOSED) colors.merged else colors.of(item.state)
    Icon(vector, contentDescription = null, tint = tint, modifier = modifier.size(size))
}
