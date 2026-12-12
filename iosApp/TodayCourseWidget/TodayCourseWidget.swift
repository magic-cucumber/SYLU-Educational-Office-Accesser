import AppIntents
import WidgetKit
import SwiftUI
import Foundation

private let widgetKind = "TodayCourseWidget"

private struct TermCourses: Decodable {
    let reloadTime: Int64
    let data: [TodayClass]
}

struct TodayClass: Decodable {
    let launchurl: URL
    let name: String
    let room: String
    let startTime: Date
    let endTime: Date

    private static let formatter: DateFormatter = {
        let value = DateFormatter()
        value.locale = Locale(identifier: "zh_CN")
        value.timeZone = TimeZone(identifier: "Asia/Shanghai")
        value.dateFormat = "HH:mm"
        return value
    }()

    var timeText: String {
        "\(Self.formatter.string(from: startTime))–\(Self.formatter.string(from: endTime))"
    }

    var progress: Double? {
        let now = Date.now
        guard startTime <= now, now < endTime else { return nil }
        return now.timeIntervalSince(startTime) / endTime.timeIntervalSince(startTime)
    }
}

struct CourseEntry: TimelineEntry {
    let date: Date
    let state: CourseState
}

enum CourseState {
    case loading
    case courses([TodayClass])
    case message(String)
}

struct Provider: TimelineProvider {
    private static let calendar: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "Asia/Shanghai")!
        return calendar
    }()

    func placeholder(in context: Context) -> CourseEntry {
        CourseEntry(date: .now, state: .loading)
    }

    func getSnapshot(in context: Context, completion: @escaping (CourseEntry) -> Void) {
        if context.isPreview {
            let sample = TodayClass(launchurl: URL(string: "eoa://course/profile/1")!,
                                    name: "高等数学", room: "A101",
                                    startTime: .now.addingTimeInterval(-2400),
                                    endTime: .now.addingTimeInterval(3300))
            completion(CourseEntry(date: .now, state: .courses([sample])))
        } else {
            completion(loadEntry(at: .now))
        }
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<CourseEntry>) -> Void) {
        let entry = loadEntry(at: .now)
        let midnight = Self.calendar.dateInterval(of: .day, for: entry.date)!.end
        var refresh = midnight
        if case .courses(let courses) = entry.state, let first = courses.first {
            refresh = min(midnight, first.startTime > entry.date ? first.startTime : first.endTime)
        }
        completion(Timeline(entries: [entry], policy: .after(refresh)))
    }

    private func loadEntry(at now: Date) -> CourseEntry {
        let empty = CourseEntry(date: now, state: .message("今日无课程"))
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .millisecondsSince1970
        guard let group = FileManager.default.containerURL(
            forSecurityApplicationGroupIdentifier: "group.top.kagg886.eoa.ios.shared"
        ), let data = try? Data(contentsOf: group.appendingPathComponent("widget_courses.json")),
           let term = try? decoder.decode(TermCourses.self, from: data) else { return empty }

        // 主 App 已按时间排序并切分冲突区间。
        let courses = term.data.filter {
            $0.endTime > now && Self.calendar.isDate($0.startTime, inSameDayAs: now)
        }
        return courses.isEmpty ? empty : CourseEntry(date: now, state: .courses(courses))
    }
}

@available(iOS 17.0, *)
struct RefreshTodayCourseWidgetIntent: AppIntent {
    static var title: LocalizedStringResource = "刷新今日课程"

    func perform() async throws -> some IntentResult {
        WidgetCenter.shared.reloadTimelines(ofKind: widgetKind)
        return .result()
    }
}

struct TodayCourseWidgetEntryView: View {
    let entry: CourseEntry

    var body: some View {
        VStack(spacing: 8) {
            header

            switch entry.state {
            case .loading:
                MessageView("Loading...")
            case .message(let text):
                MessageView(text)
            case .courses(let courses):
                CourseListView(courses: courses)
            }
        }
        .padding(12)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    private var header: some View {
        HStack {
            Text("今日课程")
                .font(.headline.bold())
                .lineLimit(1)

            Spacer()

            if #available(iOS 17.0, *) {
                Button(intent: RefreshTodayCourseWidgetIntent()) {
                    Image(systemName: "arrow.clockwise")
                        .font(.caption.bold())
                        .frame(width: 28, height: 28)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("刷新今日课程")
            }
        }
    }
}

private struct MessageView: View {
    let text: String

    init(_ text: String) {
        self.text = text
    }

    var body: some View {
        Text(text)
            .font(.footnote)
            .foregroundStyle(.secondary)
            .multilineTextAlignment(.center)
            .lineLimit(4)
            .minimumScaleFactor(0.75)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

private struct CourseListView: View {
    let courses: [TodayClass]

    var body: some View {
        VStack(spacing: 6) {
            ForEach(Array(courses.indices.prefix(2)), id: \.self) { index in
                let course = courses[index]
                Link(destination: course.launchurl) {
                    CourseRow(course: course)
                        .frame(maxHeight: .infinity)
                }
                .buttonStyle(.plain)
            }

            if courses.count == 1 {
                Color.clear.frame(maxHeight: .infinity)
            }
        }
        .padding(6)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
    }
}

private struct CourseRow: View {
    let course: TodayClass

    var body: some View {
        HStack(spacing: 6) {
            RoundedRectangle(cornerRadius: 2)
                .fill(color)
                .frame(width: 4)

            VStack(alignment: .leading, spacing: 2) {
                Text(course.name)
                    .font(.caption.bold())
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)

                HStack(spacing: 4) {
                    Text(course.timeText + (course.room.isEmpty ? "" : " - \(course.room)"))
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)

                    Spacer()

                    if let progress = course.progress {
                        Text("\(String(format: "%.2f", progress * 100))%")
                            .lineLimit(1)
                    }
                }
                .font(.caption2)
                .foregroundStyle(.secondary)
            }
        }
        .padding(.horizontal, 8)
        .padding(.vertical, 5)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        .background(.quaternary, in: RoundedRectangle(cornerRadius: 8))
        .clipped()
    }

    private var color: Color {
        let seed = course.name.unicodeScalars.reduce(UInt32(0)) {
            $0 &* 31 &+ $1.value
        }

        return Color(
            hue: Double(seed % 360) / 360,
            saturation: 0.64,
            brightness: 0.95
        )
    }
}

struct TodayCourseWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: widgetKind, provider: Provider()) { entry in
            if #available(iOS 17.0, *) {
                TodayCourseWidgetEntryView(entry: entry)
                    .containerBackground(.fill.tertiary, for: .widget)
            } else {
                TodayCourseWidgetEntryView(entry: entry)
                    .background(Color(.systemBackground))
            }
        }
        .configurationDisplayName("今日课程")
        .description("查看今天的课程安排。")
        .supportedFamilies([.systemSmall])
        .contentMarginsDisabled()
    }
}
