package top.kagg886.eoa.pages.main.home.summary.content.components

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope.ResizeMode.Companion.RemeasureToBounds
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Grade
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eygraber.compose.placeholder.PlaceholderHighlight
import com.eygraber.compose.placeholder.material3.placeholder
import com.eygraber.compose.placeholder.material3.shimmer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import top.kagg886.eoa.pages.main.home.course.detail.CourseDetailRoute
import top.kagg886.eoa.pages.main.home.course.detail.sharedBoundsKey
import top.kagg886.eoa.pages.main.home.summary.TodayClass
import top.kagg886.eoa.pages.main.home.summary.content.InProgressCourseHighlight
import top.kagg886.eoa.util.shared.LocalAnimatedContentScope
import top.kagg886.eoa.util.shared.OverlayClip
import top.kagg886.eoa.component.reveal.ContainerArrow
import top.kagg886.eoa.component.reveal.revealableAutoMeasured
import top.kagg886.eoa.util.shared.applyIf
import top.kagg886.eoa.util.shared.rememberSharedContentState
import top.kagg886.eoa.util.shared.shareBoundsComposed

private val CarouselHeight = 148.dp
private val CarouselItemSpacing = 8.dp
private val CarouselTargetSmallWidth = 52.dp
private val CarouselMinSmallWidth = 48.dp
private val CarouselMaxSmallWidth = 56.dp

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SummaryKpiCarousel(
    items: List<RankedSummaryModule>,
    inProgressCourse: InProgressCourseHighlight?,
    onItemClick: (RankedSummaryModule) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return

    val cardShape = MaterialTheme.shapes.extraLarge
    val inProgressSharedBoundsKey = (inProgressCourse?.course as? TodayClass.Single)?.let { single ->
        CourseDetailRoute(
            recordId = single.recordId,
            source = "summary",
            startTime = single.date.first,
            endTime = single.date.second,
        ).sharedBoundsKey
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val desiredLargeCount = desiredCarouselLargeCount(maxWidth)

        val scrollable = items.size > desiredLargeCount
        val carouselModifier = Modifier.fillMaxWidth().height(CarouselHeight)
            .revealableAutoMeasured(0, ContainerArrow.Bottom) {
                Text(
                    if (scrollable) "这里会优先展示你当前最关心的信息，左右滑动可以查看更多内容。"
                    else "这里会优先展示你当前最关心的信息。"
                )
            }

        val itemTutorialModifier = Modifier.revealableAutoMeasured(1, ContainerArrow.Bottom) {
            Text(
                if (scrollable) "点击缩小的卡片可以展开它，部分卡片展开后还可以点击查看详情。"
                else "部分卡片支持点击查看详情。"
            )
        }

        if (!scrollable) {
            Row(
                modifier = carouselModifier,
                horizontalArrangement = Arrangement.spacedBy(CarouselItemSpacing),
            ) {
                items.forEachIndexed { index, card ->
                    val (containerColor, contentColor) = card.tone.resolveColors()
                    val sharedKey = if (card.id == SummaryModuleId.IN_PROGRESS_COURSE) {
                        inProgressSharedBoundsKey
                    } else {
                        null
                    }
                    val cardModifier = Modifier
                        .weight(1f)
                        .applyIf(index == 0) { then(itemTutorialModifier) }
                        .fillMaxHeight()
                        .applyIf(sharedKey) { key ->
                            shareBoundsComposed(
                                sharedContentState = rememberSharedContentState(key = key),
                                animatedVisibilityScope = LocalAnimatedContentScope.current,
                                resizeMode = RemeasureToBounds,
                                clipInOverlayDuringTransition = OverlayClip(cardShape),
                            )
                        }

                    if (card.isInteractive) {
                        Surface(
                            onClick = { onItemClick(card) },
                            modifier = cardModifier,
                            shape = cardShape,
                            color = containerColor,
                            contentColor = contentColor,
                        ) {
                            CarouselCardExpandedContent(card = card)
                        }
                    } else {
                        Surface(
                            modifier = cardModifier,
                            shape = cardShape,
                            color = containerColor,
                            contentColor = contentColor,
                        ) {
                            CarouselCardExpandedContent(card = card)
                        }
                    }
                }
            }
            return@BoxWithConstraints
        }

        var displayItems by remember { mutableStateOf(items) }
        val carouselState = rememberCarouselState { displayItems.size }
        var lastHeadId by remember { mutableStateOf(items.firstOrNull()?.id) }
        var lastHeadWasP0 by remember {
            mutableStateOf(items.firstOrNull()?.tier == CarouselPriorityTier.P0_CRITICAL)
        }
        val scope = rememberCoroutineScope()

        LaunchedEffect(items) {
            if (carouselState.isScrollInProgress) {
                snapshotFlow { carouselState.isScrollInProgress }.first { !it }
            }
            val orderChanged = items.map { it.id } != displayItems.map { it.id }
            val newHead = items.firstOrNull()
            val hasNewP0AtHead = newHead?.tier == CarouselPriorityTier.P0_CRITICAL &&
                (newHead.id != lastHeadId || !lastHeadWasP0)
            val prevIndex = carouselState.currentItem
            val anchoredId = displayItems.getOrNull(prevIndex)?.id

            displayItems = items
            lastHeadId = newHead?.id
            lastHeadWasP0 = newHead?.tier == CarouselPriorityTier.P0_CRITICAL

            if (items.isNotEmpty()) {
                if (hasNewP0AtHead) {
                    carouselState.animateScrollToItem(0)
                } else if (orderChanged && prevIndex > 0) {
                    val target = items.indexOfFirst { it.id == anchoredId }
                        .takeIf { it >= 0 }
                        ?: prevIndex.coerceIn(0, items.lastIndex)
                    if (target != prevIndex) {
                        carouselState.scrollToItem(target)
                    }
                }
            }
        }

        val density = LocalDensity.current
        // Match Pager's integer page size and spacing so fractional offsets don't clip the end cards.
        val preferredWidth = with(density) {
            computeEqualWidthCarouselItemWidth(
                innerWidth = maxWidth,
                largeCount = desiredLargeCount,
                itemSpacing = CarouselItemSpacing.roundToPx().toDp(),
                targetSmallWidth = CarouselTargetSmallWidth,
            ).roundToPx().toDp()
        }
        val layoutDirection = LocalLayoutDirection.current

        HorizontalMultiBrowseCarousel(
            state = carouselState,
            preferredItemWidth = preferredWidth,
            modifier = carouselModifier,
            itemSpacing = CarouselItemSpacing,
            minSmallItemWidth = CarouselMinSmallWidth,
            maxSmallItemWidth = CarouselMaxSmallWidth,
            contentPadding = PaddingValues(0.dp),
        ) { index ->
            val card = displayItems.getOrNull(index) ?: return@HorizontalMultiBrowseCarousel
            val (containerColor, contentColor) = card.tone.resolveColors()
            val icon = card.id.resolveIcon()
            val sharedKey = if (card.id == SummaryModuleId.IN_PROGRESS_COURSE) {
                inProgressSharedBoundsKey
            } else {
                null
            }

            Surface(
                onClick = {
                    val info = carouselItemDrawInfo
                    val smallPx = with(density) { CarouselMaxSmallWidth.toPx() }
                    val progress = if (info.maxSize <= smallPx + 1f) {
                        1f
                    } else {
                        ((info.size - smallPx) / (info.maxSize - smallPx)).coerceIn(0f, 1f)
                    }
                    if (progress < 0.7f) {
                        scope.launch { carouselState.animateScrollToItem(index) }
                    } else if (card.isInteractive) {
                        onItemClick(card)
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .applyIf(index == carouselState.currentItem) { then(itemTutorialModifier) }
                    .applyIf(sharedKey) { key ->
                        shareBoundsComposed(
                            sharedContentState = rememberSharedContentState(key = key),
                            animatedVisibilityScope = LocalAnimatedContentScope.current,
                            resizeMode = RemeasureToBounds,
                            clipInOverlayDuringTransition = OverlayClip(cardShape),
                        )
                    }
                    .maskClip(cardShape),
                color = containerColor,
                contentColor = contentColor,
            ) {
                Box(Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val info = carouselItemDrawInfo
                                val smallPx = CarouselMaxSmallWidth.toPx()
                                val expandProgress = if (info.maxSize <= smallPx + 1f) {
                                    1f
                                } else {
                                    ((info.size - smallPx) / (info.maxSize - smallPx)).coerceIn(0f, 1f)
                                }
                                alpha = ((expandProgress - 0.58f) / 0.30f).coerceIn(0f, 1f)
                            },
                    ) {
                        CarouselCardExpandedContent(
                            card = card,
                            textColumnModifier = Modifier.graphicsLayer {
                                val shift = (carouselItemDrawInfo.maskRect.left - 4.dp.toPx())
                                    .coerceAtLeast(0f)
                                translationX = if (layoutDirection == LayoutDirection.Rtl) {
                                    -shift
                                } else {
                                    shift
                                }
                            },
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val info = carouselItemDrawInfo
                                val smallPx = CarouselMaxSmallWidth.toPx()
                                val expandProgress = if (info.maxSize <= smallPx + 1f) {
                                    1f
                                } else {
                                    ((info.size - smallPx) / (info.maxSize - smallPx)).coerceIn(0f, 1f)
                                }
                                val collapsedAlpha = ((0.42f - expandProgress) / 0.30f).coerceIn(0f, 1f)
                                alpha = collapsedAlpha
                                val scale = 0.85f + 0.15f * collapsedAlpha
                                scaleX = scale
                                scaleY = scale
                                translationX =
                                    ((info.maskRect.left + info.maskRect.right) / 2f) - (size.width / 2f)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = card.category,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SummaryKpiCarouselPlaceholder(
    modifier: Modifier = Modifier,
) {
    val cardShape = MaterialTheme.shapes.extraLarge
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val largeCount = desiredCarouselLargeCount(maxWidth)
        Row(
            modifier = Modifier.fillMaxWidth().height(CarouselHeight),
            horizontalArrangement = Arrangement.spacedBy(CarouselItemSpacing),
        ) {
            repeat(largeCount) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .placeholder(
                            visible = true,
                            shape = cardShape,
                            highlight = PlaceholderHighlight.shimmer(),
                        ),
                    shape = cardShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {}
            }
            if (largeCount < 4) {
                Surface(
                    modifier = Modifier
                        .width(CarouselTargetSmallWidth)
                        .fillMaxHeight()
                        .placeholder(
                            visible = true,
                            shape = cardShape,
                            highlight = PlaceholderHighlight.shimmer(),
                        ),
                    shape = cardShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {}
            }
        }
    }
}

@Composable
private fun CarouselCardExpandedContent(
    card: RankedSummaryModule,
    textColumnModifier: Modifier = Modifier,
) {
    Box(Modifier.fillMaxSize()) {
        Icon(
            imageVector = card.id.resolveIcon(),
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 14.dp, y = 14.dp)
                .size(76.dp)
                .rotate(15f),
            tint = LocalContentColor.current.copy(alpha = 0.12f),
        )
        Column(
            modifier = textColumnModifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = card.category,
                        style = MaterialTheme.typography.labelMedium,
                        color = LocalContentColor.current.copy(alpha = 0.80f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    card.badges.forEach { badge ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = LocalContentColor.current.copy(alpha = 0.14f),
                            contentColor = LocalContentColor.current,
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
                Text(
                    text = card.headline,
                    style = MaterialTheme.typography.titleSmall,
                    color = LocalContentColor.current.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = card.metricText,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                autoSize = TextAutoSize.StepBased(
                    minFontSize = 18.sp,
                    maxFontSize = 26.sp,
                    stepSize = 1.sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun CarouselCardTone.resolveColors(): Pair<Color, Color> = when (this) {
    CarouselCardTone.PRIMARY_CONTAINER ->
        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer

    CarouselCardTone.SECONDARY_CONTAINER ->
        MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer

    CarouselCardTone.TERTIARY_CONTAINER ->
        MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer

    CarouselCardTone.ERROR_CONTAINER ->
        MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer

    CarouselCardTone.SURFACE_CONTAINER_HIGH ->
        MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurface
}

internal fun SummaryModuleId.resolveIcon(): ImageVector = when (this) {
    SummaryModuleId.IN_PROGRESS_COURSE -> Icons.Default.Schedule
    SummaryModuleId.UPCOMING_EXAMS -> Icons.AutoMirrored.Filled.EventNote
    SummaryModuleId.TODAY_REMAINING -> Icons.Default.Today
    SummaryModuleId.TOMORROW_COURSES -> Icons.Default.Event
    SummaryModuleId.TERM_PROGRESS -> Icons.Default.School
    SummaryModuleId.UNREAD_NOTICES -> Icons.Default.Notifications
    SummaryModuleId.COMPLETED_EXAMS -> Icons.Default.Grade
    SummaryModuleId.EXPERIMENT_CLASSES -> Icons.Default.Science
    SummaryModuleId.WEEKLY_LOAD -> Icons.Default.DateRange
    SummaryModuleId.SEMESTER_COURSES -> Icons.AutoMirrored.Filled.MenuBook
}
