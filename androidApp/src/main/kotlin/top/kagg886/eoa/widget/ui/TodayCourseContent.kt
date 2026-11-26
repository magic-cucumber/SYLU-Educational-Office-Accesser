package top.kagg886.eoa.widget.ui

import android.annotation.SuppressLint
import android.graphics.Paint
import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.View
import android.widget.RemoteViews
import android.widget.TextView
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.toLocalDateTime
import top.kagg886.eoa.AppActivity
import top.kagg886.eoa.androidApp.R
import top.kagg886.eoa.widget.LocalInnerRadius
import top.kagg886.eoa.widget.repository.TodayClass
import top.kagg886.eoa.widget.util.WidgetUtils
import top.kagg886.util.toFixed
import kotlin.random.Random
import kotlin.time.Clock

private val CourseSpacing = 8.dp
private val MaxCourseGap = 8.dp
private const val MaxColumnChildren = 10
private val HeaderFontSize = 16.sp
private val CourseTimeFormat = LocalTime.Format {
    hour()
    chars(":")
    minute()
}

@SuppressLint("RestrictedApi")
@Composable
fun TodayCourseContent(
    courses: Result<List<TodayClass>>?,
    modifier: GlanceModifier = GlanceModifier
) {
    val widgetSize = LocalSize.current
    val outerPadding = LocalInnerRadius.current / 2
    val headerHeight = maxOf(32.dp, measureHeaderTextHeight())
    val (nameHeight, detailHeight) = measureCourseTextHeights(courses?.getOrNull().orEmpty())
    val layout = CourseLayout(
        size = DpSize(
            width = (widgetSize.width - outerPadding * 2).coerceAtLeast(0.dp),
            height = (widgetSize.height - outerPadding * 2 - headerHeight - CourseSpacing).coerceAtLeast(0.dp)
        ),
        nameHeight = nameHeight,
        detailHeight = detailHeight
    )

    Box(modifier = modifier.clickable(actionStartActivity<AppActivity>())) {
        Column(modifier = GlanceModifier.fillMaxSize()) {
            Row(
                modifier = GlanceModifier.fillMaxWidth().height(headerHeight),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(modifier = GlanceModifier.width(CourseSpacing))
                Text(
                    text = "今日课程",
                    style = TextStyle(
                        fontSize = HeaderFontSize,
                        fontWeight = FontWeight.Bold,
                        color = ColorProvider(MaterialTheme.colorScheme.onSurface)
                    ),
                    modifier = GlanceModifier.defaultWeight(),
                    maxLines = 1
                )

                //1. Glance 把 .clickable() 移到刷新按钮外面新生成的包装层。这个包装层的 XML 没有声明 android:id。
                //2. 小米 Launcher 用 Glance 分配的动作目标 ID 找到包装节点，把刷新回调写进它的 controller。Flutter 节点自身的 viewId 仍是 null。
                //3. 小米 Launcher 收到标题或课卡间隙的点击后，在外层容器内查找可点击的子节点，搜索到了刷新包装节点。
                //4. 小米 Launcher 发现该节点的 viewId 为 null，便跳过坐标检查。刷新按钮即使在点击坐标之外，也会被选中。
                //5. 小米 Launcher 执行刷新回调并把点击标记为已处理，外层 Box 的打开应用回调因此没有执行。

                //修复方案为将点击挪到里面，让 Glance 选中带 viewId 的 RemoteView。

                Box(
                    modifier = GlanceModifier
                        .padding(4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        modifier = GlanceModifier.size(24.dp)
                            .clickable(WidgetUtils.createRefreshWidgetAction()),
                        provider = ImageProvider(android.R.drawable.ic_popup_sync),
                        contentDescription = "刷新",
                        colorFilter = ColorFilter.tint(ColorProvider(MaterialTheme.colorScheme.onSurface))
                    )
                }
            }
            Spacer(modifier = GlanceModifier.height(CourseSpacing))
            Box(modifier = GlanceModifier.fillMaxWidth().height(layout.size.height)) {
                when {
                    courses == null -> EmptyCoursesView("Loading...")
                    courses.isFailure -> EmptyCoursesView(courses.exceptionOrNull()?.message ?: "课程加载失败")
                    else -> CoursesList(courses.getOrThrow(), layout)
                }
            }
        }
    }
}

@SuppressLint("RestrictedApi")
@Composable
private fun EmptyCoursesView(message: String) {
    Box(
        modifier = GlanceModifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            style = TextStyle(
                fontSize = 14.sp,
                color = ColorProvider(MaterialTheme.colorScheme.onSurface)
            )
        )
    }
}

@Composable
private fun CoursesList(courses: List<TodayClass>, layout: CourseLayout) {
    val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
    val upcomingCourses = courses.filter { it.date.second > now }
    val visibleCourses = upcomingCourses.take(layout.capacity)
    if (upcomingCourses.isEmpty()) {
        EmptyCoursesView(if (courses.isEmpty()) "今日无课程!" else "今日课程已结束")
        return
    }
    if (visibleCourses.isEmpty()) {
        EmptyCoursesView("空间不足，点击查看课程")
        return
    }

    val radius = LocalInnerRadius.current
    val rows = layout.rowsFor(visibleCourses.size)
    CourseRows(visibleCourses.indices) { index ->
        val course = visibleCourses[index]
        val topRadius = if (index == 0) radius else 0.dp
        val bottomRadius = if (index == visibleCourses.lastIndex) radius else 0.dp
        val bottomGap = if (index == visibleCourses.lastIndex) 0.dp else rows.gap
        val action = if (course.conflict) {
            WidgetUtils.createCourseConflictAction(course.date.first, course.date.second)
        } else {
            WidgetUtils.createCourseDetailAction(course.recordId)
        }

        // One Column child per card with its gap below.
        Box(modifier = GlanceModifier.fillMaxWidth().height(rows.cardHeight + bottomGap)) {
            Card(
                size = DpSize(layout.size.width, rows.cardHeight),
                modifier = GlanceModifier.clickable(action),
                corner = RoundedCornerShape(
                    topStart = topRadius,
                    topEnd = topRadius,
                    bottomStart = bottomRadius,
                    bottomEnd = bottomRadius
                ),
                backgroundColor = MaterialTheme.colorScheme.surfaceVariant
            ) {
                CourseItem(course, layout)
            }
        }
    }
}

@Composable
private fun CourseRows(indices: IntRange, content: @Composable (Int) -> Unit) {
    val remainingCount = indices.last - indices.first + 1
    val directCount = if (remainingCount > MaxColumnChildren) MaxColumnChildren - 1 else remainingCount
    val nextIndex = indices.first + directCount
    Column(modifier = GlanceModifier.fillMaxWidth()) {
        for (index in indices.first until nextIndex) {
            content(index)
        }
        // Glance limits direct children, so reserve one slot for the remaining rows.
        if (nextIndex <= indices.last) {
            CourseRows(nextIndex..indices.last, content)
        }
    }
}

@SuppressLint("RestrictedApi")
@Composable
private fun CourseItem(course: TodayClass, layout: CourseLayout) {
    val color = MaterialTheme.colorScheme.onSurface
    val accentColor = remember(course.name) {
        Color.hsv(
            hue = Random(course.name.hashCode()).nextInt(36000) / 100f,
            saturation = 0.6412f,
            value = 1f
        )
    }
    val detail = course.detailText()
    val progressText = course.progress?.let { "${(it * 100).toFixed(2)}%" }
    Row(
        modifier = GlanceModifier.fillMaxSize().padding(CourseSpacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Card(
            size = DpSize(4.dp, layout.nameHeight + layout.detailHeight),
            corner = RoundedCornerShape(2.dp),
            backgroundColor = accentColor
        ) {}
        Spacer(modifier = GlanceModifier.width(CourseSpacing))
        Column(modifier = GlanceModifier.defaultWeight()) {
            CourseText(
                name = course.name,
                progress = progressText,
                detail = detail,
                color = color,
                layout = layout,
            )
        }
    }
}

@Composable
private fun CourseText(
    name: String,
    progress: String?,
    detail: String,
    color: Color,
    layout: CourseLayout,
) {
    val packageName = LocalContext.current.packageName
    val views = remember(packageName, name, progress, detail, color) {
        RemoteViews(packageName, R.layout.widget_course_text).apply {
            setTextViewText(R.id.widget_course_name_text, name)
            setTextColor(R.id.widget_course_name_text, color.toArgb())
            setTextViewText(R.id.widget_course_progress_text, progress)
            setTextColor(R.id.widget_course_progress_text, color.toArgb())
            setViewVisibility(R.id.widget_course_progress_text, if (progress == null) View.GONE else View.VISIBLE)
            setTextViewText(R.id.widget_course_detail_text, detail)
            setTextColor(R.id.widget_course_detail_text, color.toArgb())
        }
    }
    // Xiaomi Launcher can clear the first row when applying a second sibling RemoteViews.
    AndroidRemoteViews(views, modifier = GlanceModifier.fillMaxWidth().height(layout.nameHeight + layout.detailHeight))
}

private fun TodayClass.detailText(): String {
    val time = date.first.time.format(CourseTimeFormat)
    return if (conflict) time else "$time • $location"
}

private data class CourseLayout(
    val size: DpSize,
    val nameHeight: Dp,
    val detailHeight: Dp
) {
    val minCardHeight: Dp = nameHeight + detailHeight + CourseSpacing * 2
    val capacity: Int = if (size.width > 0.dp) (size.height / minCardHeight).toInt() else 0

    fun rowsFor(itemCount: Int): CourseRowLayout {
        if (itemCount == 0) return CourseRowLayout(0.dp, 0.dp)
        val gapCount = itemCount - 1
        val remainingHeight = (size.height - minCardHeight * itemCount).coerceAtLeast(0.dp)
        val gap = if (gapCount == 0) 0.dp else minOf(MaxCourseGap, remainingHeight / gapCount)
        val fillsHeight = itemCount == capacity
        val cardHeight = if (fillsHeight) {
            ((size.height - gap * gapCount) / itemCount).coerceAtLeast(minCardHeight)
        } else {
            minCardHeight
        }
        return CourseRowLayout(cardHeight, gap)
    }
}

private data class CourseRowLayout(val cardHeight: Dp, val gap: Dp)

@Composable
private fun measureHeaderTextHeight(): Dp {
    val density = LocalDensity.current
    return remember(density) {
        val metrics = Paint().apply {
            typeface = Typeface.DEFAULT_BOLD
            textSize = with(density) { HeaderFontSize.toPx() }
        }.fontMetricsInt
        with(density) { (metrics.bottom - metrics.top).coerceAtLeast(1).toDp() }
    }
}

@Composable
private fun measureCourseTextHeights(courses: List<TodayClass>): Pair<Dp, Dp> {
    val context = LocalContext.current
    val density = LocalDensity.current
    return remember(context, density, courses) {
        val inflater = LayoutInflater.from(context)
        val textLayout = inflater.inflate(R.layout.widget_course_text, null)
        val name = textLayout.findViewById<TextView>(R.id.widget_course_name_text)
        val progress = textLayout.findViewById<TextView>(R.id.widget_course_progress_text)
        val detail = textLayout.findViewById<TextView>(R.id.widget_course_detail_text)
        // Use the same TextViews and text as the widget so fallback glyphs contribute to the line height.
        val nameHeight = courses.maxOfOrNull { name.measureLineHeight(it.name) } ?: name.measureLineHeight("")
        val detailHeight =
            courses.maxOfOrNull { detail.measureLineHeight(it.detailText()) } ?: detail.measureLineHeight("")
        with(density) { maxOf(nameHeight, progress.measureLineHeight("100.00%")).toDp() to detailHeight.toDp() }
    }
}

private fun TextView.measureLineHeight(value: String): Int {
    text = value
    val unbounded = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
    measure(unbounded, unbounded)
    return measuredHeight
}
