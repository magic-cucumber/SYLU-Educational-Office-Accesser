package top.kagg886.eoa.component.bottomsheet

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavBackStackEntry
import androidx.navigation.compose.currentBackStackEntryAsState
import com.dokar.sonner.ToasterState
import com.dokar.sonner.rememberToasterState
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.orbitmvi.orbit.compose.collectAsState
import top.kagg886.backend.config.AppSettingsMMKVType
import top.kagg886.eoa.LocalNavController
import top.kagg886.eoa.LocalSnackBarHost
import top.kagg886.eoa.component.dialog.LocalDialogHostState
import top.kagg886.eoa.component.snack.EOAToaster
import top.kagg886.eoa.pages.rootViewModel
import top.kagg886.eoa.util.PredictiveBackHandler
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt


/**
 * A bottom-sheet page which lives in the current composition instead of opening another window.
 * Its drag state is deliberately kept private so callers only provide static page content.
 *
 * @param initialPopupType the position the sheet animates to when first shown.
 * Must not be [SheetPosition.Hidden]; if [SheetPosition.PartiallyExpanded] has no anchor
 * (sheet taller than half the screen), it falls back to [SheetPosition.Expanded].
 * @param popupTypeChangeRequest decides which positions the sheet may settle at:
 * positions for which it returns `false` are excluded from the drag anchors,
 * so neither gestures nor programmatic animations can reach them.
 * It must at least allow [SheetPosition.Expanded].
 */
@Composable
fun BottomSheetPageScaffold(
    modifier: Modifier = Modifier,
    snack: ToasterState = rememberToasterState(),
    maxExpandedHeight: Dp = Dp.Unspecified,
    initialPopupType: SheetPosition = SheetPosition.PartiallyExpanded,
    popupTypeChangeRequest: (SheetPosition) -> Boolean = { true },
    content: @Composable BottomSheetPageScaffoldScope.() -> Unit = {}
) {
    require(maxExpandedHeight == Dp.Unspecified || maxExpandedHeight > 0.dp) {
        "maxExpandedHeight must be positive or Dp.Unspecified."
    }
    require(initialPopupType != SheetPosition.Hidden) {
        "initialPopupType must not be SheetPosition.Hidden."
    }
    require(popupTypeChangeRequest(SheetPosition.Expanded)) {
        "popupTypeChangeRequest must allow SheetPosition.Expanded."
    }

    Box(Modifier.fillMaxSize()) {
        val dialogHostState = LocalDialogHostState.current
        val navigation = LocalNavController.current
        val owner = LocalLifecycleOwner.current
        val entry = remember(navigation, owner) {
            owner as? NavBackStackEntry ?: navigation.currentBackStackEntry
        }
        val currentEntry by navigation.currentBackStackEntryAsState()
        val scope = rememberCoroutineScope()
        val animationSpec = tween<Float>(durationMillis = 320, easing = FastOutSlowInEasing)
        val sheetShape =
            RoundedCornerShape(topStart = SheetCornerRadius, topEnd = SheetCornerRadius)
        val allowProgrammaticTransition = remember { mutableStateOf(false) }
        var closeRequested by remember { mutableStateOf(false) }
        var predictiveBackOffset by remember { mutableStateOf<Float?>(null) }
        var predictiveBackStartOffset by remember { mutableFloatStateOf(0f) }
        var predictiveBackStartMaskProgress by remember { mutableFloatStateOf(0f) }
        var predictiveBackTarget by remember { mutableStateOf<SheetPosition?>(null) }
        var predictiveBackInProgress by remember { mutableStateOf(false) }
        var predictiveBackAnimationJob by remember { mutableStateOf<Job?>(null) }
        val popupTypeChangeRequestState = rememberUpdatedState(popupTypeChangeRequest)
        lateinit var draggableState: AnchoredDraggableState<SheetPosition>

        fun requestRouteDismiss(): Boolean {
            if (closeRequested || entry == null || navigation.currentBackStackEntry != entry) return false
            closeRequested = true
            navigation.popBackStack()
            return true
        }

        fun closeTarget(): SheetPosition? {
            val target = when (draggableState.settledValue) {
                SheetPosition.Expanded -> when {
                    draggableState.anchors.hasPositionFor(SheetPosition.PartiallyExpanded) ->
                        SheetPosition.PartiallyExpanded

                    draggableState.anchors.hasPositionFor(SheetPosition.Hidden) ->
                        SheetPosition.Hidden

                    else -> null
                }

                SheetPosition.PartiallyExpanded ->
                    if (draggableState.anchors.hasPositionFor(SheetPosition.Hidden)) {
                        SheetPosition.Hidden
                    } else {
                        null
                    }

                SheetPosition.Hidden -> null
            }
            return target?.takeIf { popupTypeChangeRequestState.value(it) }
        }

        fun onClose(): Boolean {
            if (
                closeRequested ||
                predictiveBackInProgress ||
                entry == null ||
                navigation.currentBackStackEntry != entry
            ) {
                return false
            }
            val target = closeTarget() ?: return false

            if (target == SheetPosition.Hidden && !requestRouteDismiss()) {
                return false
            }

            scope.launch {
                allowProgrammaticTransition.value = true
                try {
                    draggableState.animateTo(target, animationSpec)
                } finally {
                    allowProgrammaticTransition.value = false
                }
            }
            return true
        }

        fun onDismiss(): Boolean {
            if (
                closeRequested ||
                predictiveBackInProgress ||
                entry == null ||
                navigation.currentBackStackEntry != entry
            ) {
                return false
            }
            if (
                !draggableState.anchors.hasPositionFor(SheetPosition.Hidden) ||
                !popupTypeChangeRequestState.value(SheetPosition.Hidden)
            ) {
                return false
            }
            if (!requestRouteDismiss()) return false

            scope.launch {
                allowProgrammaticTransition.value = true
                try {
                    draggableState.animateTo(SheetPosition.Hidden, animationSpec)
                } finally {
                    allowProgrammaticTransition.value = false
                }
            }
            return true
        }

        fun updatePredictiveBack(progress: Float) {
            val target = predictiveBackTarget ?: return
            val targetOffset = draggableState.anchors.positionOf(target)
            if (targetOffset.isNaN()) return
            predictiveBackOffset = predictiveBackStartOffset +
                    (targetOffset - predictiveBackStartOffset) * progress.coerceIn(0f, 1f)
            // Collapsing to the partial anchor does not dismiss the overlay.
            if (target == SheetPosition.Hidden) {
                dialogHostState?.syncBackground(
                    predictiveBackStartMaskProgress +
                            (1f - predictiveBackStartMaskProgress) * progress.coerceIn(0f, 1f)
                )
            }
        }

        fun finishPredictiveBack(commit: Boolean) {
            predictiveBackAnimationJob?.cancel()
            predictiveBackAnimationJob = scope.launch {
                val target = predictiveBackTarget?.takeIf {
                    commit && draggableState.anchors.hasPositionFor(it) &&
                            popupTypeChangeRequestState.value(it)
                }
                val endOffset = if (target != null) {
                    draggableState.anchors.positionOf(target)
                } else {
                    draggableState.requireOffset()
                }
                val startOffset = predictiveBackOffset ?: draggableState.requireOffset()
                val fullDistance = predictiveBackTarget?.let {
                    abs(draggableState.anchors.positionOf(it) - predictiveBackStartOffset)
                } ?: 0f
                val remainingFraction = if (fullDistance > 0f) {
                    (abs(endOffset - startOffset) / fullDistance).coerceIn(0f, 1f)
                } else 1f
                val startMaskProgress = dialogHostState?.dismissProgress ?: 0f
                val endMaskProgress = if (target == SheetPosition.Hidden) 1f else 0f
                animate(
                    0f,
                    1f,
                    animationSpec = tween(
                        durationMillis = (320 * remainingFraction).roundToInt().coerceAtLeast(1),
                        easing = FastOutSlowInEasing
                    )
                ) { fraction, _ ->
                    predictiveBackOffset = startOffset + (endOffset - startOffset) * fraction
                    dialogHostState?.syncBackground(
                        startMaskProgress + (endMaskProgress - startMaskProgress) * fraction
                    )
                }
                if (target != null) {
                    allowProgrammaticTransition.value = true
                    try {
                        draggableState.snapTo(target)
                    } finally {
                        allowProgrammaticTransition.value = false
                    }
                }
                predictiveBackOffset = null
                predictiveBackInProgress = false
                predictiveBackTarget = null
                // Pop only after the interactive closing animation has finished.
                if (target == SheetPosition.Hidden) requestRouteDismiss()
            }
        }

        @Suppress("DEPRECATION")
        val state = remember {
            AnchoredDraggableState(
                initialValue = SheetPosition.Hidden,
                confirmValueChange = { target ->
                    if (allowProgrammaticTransition.value) {
                        true
                    } else {
                        val current = draggableState.settledValue
                        val isClosing = when (current) {
                            SheetPosition.Expanded ->
                                target == SheetPosition.PartiallyExpanded ||
                                        target == SheetPosition.Hidden

                            SheetPosition.PartiallyExpanded -> target == SheetPosition.Hidden
                            SheetPosition.Hidden -> false
                        }
                        if (isClosing) popupTypeChangeRequestState.value(target) else true
                    }
                }
            )
        }
        draggableState = state
        val draggableInteractionSource = remember { MutableInteractionSource() }
        val isDragging by draggableInteractionSource.collectIsDraggedAsState()
        val flingBehavior = AnchoredDraggableDefaults.flingBehavior(
            state = draggableState,
            positionalThreshold = { distance -> distance * 0.5f },
            animationSpec = animationSpec
        )
        var initialTarget by remember { mutableStateOf<SheetPosition?>(null) }

        LaunchedEffect(initialTarget) {
            initialTarget?.let { draggableState.animateTo(it, animationSpec) }
        }

        // targetValue can change while the pointer is still down. Only dismiss after the
        // Do not dismiss while targetValue changes under the pointer; wait for release.
        LaunchedEffect(draggableState) {
            var hasBeenVisible = false
            snapshotFlow {
                Triple(
                    isDragging || predictiveBackInProgress,
                    draggableState.targetValue,
                    draggableState.settledValue
                )
            }.collect { (dragging, target, settled) ->
                if (settled != SheetPosition.Hidden) hasBeenVisible = true
                if (
                    !dragging &&
                    hasBeenVisible &&
                    target == SheetPosition.Hidden
                ) {
                    requestRouteDismiss()
                }
            }
        }

        PredictiveBackHandler(
            enabled = draggableState.settledValue != SheetPosition.Hidden &&
                    !closeRequested && entry != null && currentEntry == entry,
            onBackStarted = { event ->
                predictiveBackAnimationJob?.cancel()
                predictiveBackStartOffset = predictiveBackOffset ?: draggableState.requireOffset()
                predictiveBackStartMaskProgress = dialogHostState?.dismissProgress ?: 0f
                predictiveBackTarget = closeTarget()
                predictiveBackInProgress = true
                predictiveBackOffset = predictiveBackStartOffset
                // The first observed event may already have non-zero progress.
                updatePredictiveBack(event.progress)
            },
            onBackProgressed = { event -> updatePredictiveBack(event.progress) },
            onBackCancelled = { finishPredictiveBack(commit = false) }
        ) {
            if (predictiveBackInProgress) {
                finishPredictiveBack(commit = true)
            } else {
                // Button/keyboard back has no predictive gesture events.
                onClose()
            }
        }

        CompositionLocalProvider(LocalSnackBarHost provides snack) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = null,
                        indication = null,
                        onClick = { onClose() }
                    ),
                contentAlignment = Alignment.TopCenter
            ) {
                val fullHeightPx = constraints.maxHeight.toFloat()
                val density = LocalDensity.current
                val sheetMaxHeight =
                    if (maxExpandedHeight != Dp.Unspecified) minOf(
                        maxHeight,
                        maxExpandedHeight
                    ) else maxHeight
                val sheetMaxHeightPx = with(density) { sheetMaxHeight.toPx() }
                val dragHandleHeightPx = with(density) { DragHandleContainerHeight.toPx() }
                val bottomInsetPx = WindowInsets.safeDrawing.getBottom(density).toFloat()
                val initialContentHeight = (
                        minOf(fullHeightPx / 2f, sheetMaxHeightPx) -
                                dragHandleHeightPx -
                                bottomInsetPx
                        ).roundToInt().coerceAtLeast(0)
                val sheetScope = remember(
                    navigation,
                    entry,
                    draggableState,
                    fullHeightPx,
                    dragHandleHeightPx,
                    bottomInsetPx,
                    initialContentHeight
                ) {
                    BottomSheetPageScaffoldScopeImpl(
                        minimumContentHeight = initialContentHeight,
                        visibleContentHeight = {
                            val sheetOffset = predictiveBackOffset ?: draggableState.offset
                                .takeUnless(Float::isNaN)
                                ?: fullHeightPx
                            (fullHeightPx - sheetOffset - dragHandleHeightPx - bottomInsetPx)
                                .roundToInt()
                                .coerceAtLeast(0)
                        },
                        onClose = { onClose() },
                        onDismiss = { onDismiss() },
                    )
                }

                Surface(
                    modifier = modifier
                        .widthIn(max = SheetMaxWidth)
                        .fillMaxWidth()
                        .height(sheetMaxHeight)
                        .offset {
                            IntOffset(
                                x = 0,
                                y = (predictiveBackOffset ?: draggableState.offset)
                                    .takeUnless(Float::isNaN)
                                    ?.roundToInt()
                                    ?: constraints.maxHeight
                            )
                        }
                        .onSizeChanged { sheetSize ->
                            val expandedOffset = max(0f, fullHeightPx - sheetSize.height)
                            val hasPartialAnchor = sheetSize.height > fullHeightPx / 2f
                            val anchors = DraggableAnchors {
                                if (popupTypeChangeRequest(SheetPosition.Hidden)) {
                                    SheetPosition.Hidden at fullHeightPx
                                }
                                if (hasPartialAnchor &&
                                    popupTypeChangeRequest(SheetPosition.PartiallyExpanded)
                                ) {
                                    SheetPosition.PartiallyExpanded at fullHeightPx / 2f
                                }
                                SheetPosition.Expanded at expandedOffset
                            }
                            val target = when {
                                anchors.hasPositionFor(draggableState.targetValue) ->
                                    draggableState.targetValue

                                anchors.hasPositionFor(SheetPosition.Expanded) ->
                                    SheetPosition.Expanded

                                anchors.hasPositionFor(SheetPosition.PartiallyExpanded) ->
                                    SheetPosition.PartiallyExpanded

                                else -> SheetPosition.Hidden
                            }
                            draggableState.updateAnchors(anchors, target)
                            if (initialTarget == null) {
                                initialTarget = when (initialPopupType) {
                                    SheetPosition.Hidden -> error("unreachable")
                                    SheetPosition.PartiallyExpanded -> {
                                        if (anchors.hasPositionFor(SheetPosition.PartiallyExpanded)) {
                                            SheetPosition.PartiallyExpanded
                                        } else {
                                            SheetPosition.Expanded
                                        }
                                    }

                                    SheetPosition.Expanded -> SheetPosition.Expanded
                                }
                            }
                        }
                        .imePadding()
                        .clickable(
                            interactionSource = null,
                            indication = null,
                            onClick = {}
                        ),
                    shape = sheetShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 1.dp,
                    shadowElevation = 6.dp
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .anchoredDraggable(
                                    state = draggableState,
                                    enabled = !predictiveBackInProgress && !closeRequested,
                                    orientation = Orientation.Vertical,
                                    interactionSource = draggableInteractionSource,
                                    flingBehavior = flingBehavior
                                )
                                .clickable(
                                    interactionSource = null,
                                    indication = null
                                ) {
                                    onClose()
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                Modifier
                                    .width(32.dp)
                                    .height(4.dp)
                                    .background(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                            alpha = 0.4f
                                        ),
                                        shape = RoundedCornerShape(2.dp)
                                    )
                            )
                        }
                        sheetScope.content()
                    }
                }
            }
        }

        val model = rootViewModel()
        val rootState by model.collectAsState()
        val theme by rootState.theme.collectAsState()
        val dark = theme == AppSettingsMMKVType.AppTheme.Dark ||
                (theme == AppSettingsMMKVType.AppTheme.SystemDefault && isSystemInDarkTheme())

        EOAToaster(
            state = snack,
            dark = dark,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

enum class SheetPosition {
    Hidden,
    PartiallyExpanded,
    Expanded
}

private val SheetMaxWidth = 640.dp
private val DragHandleContainerHeight = 24.dp
private val SheetCornerRadius = 28.dp
