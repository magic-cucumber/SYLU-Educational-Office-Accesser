import SwiftUI
import WidgetKit
import UIKit
import EOABridge

private enum AppRuntime {
    // Share the same buffered flow between Scene callbacks, URLs, and Compose.
    static let store = AppStore()

    static func handleShortcut(_ shortcutItem: UIApplicationShortcutItem) -> Bool {
        switch shortcutItem.type {
        case "eoa://home/summary", "eoa://course/list", "eoa://home/second-class",
             "eoa://exam/list", "eoa://gpa/list":
            return store.openUrl(url: shortcutItem.type)
        default:
            return false
        }
    }
}

final class ShortcutSceneDelegate: NSObject, UIWindowSceneDelegate {
    private var pendingShortcut: UIApplicationShortcutItem?

    func scene(
        _ scene: UIScene,
        willConnectTo session: UISceneSession,
        options connectionOptions: UIScene.ConnectionOptions
    ) {
        pendingShortcut = connectionOptions.shortcutItem
    }

    func sceneDidBecomeActive(_ scene: UIScene) {
        guard let shortcutItem = pendingShortcut else { return }
        pendingShortcut = nil
        _ = AppRuntime.handleShortcut(shortcutItem)
    }

    func windowScene(
        _ windowScene: UIWindowScene,
        performActionFor shortcutItem: UIApplicationShortcutItem,
        completionHandler: @escaping (Bool) -> Void
    ) {
        completionHandler(AppRuntime.handleShortcut(shortcutItem))
    }
}

final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        AppRuntime.store.startSync {
            WidgetCenter.shared.reloadTimelines(ofKind: "TodayCourseWidget")
        }
        return true
    }

    func application(
        _ application: UIApplication,
        configurationForConnecting connectingSceneSession: UISceneSession,
        options: UIScene.ConnectionOptions
    ) -> UISceneConfiguration {
        let configuration = UISceneConfiguration(
            name: nil,
            sessionRole: connectingSceneSession.role
        )
        configuration.delegateClass = ShortcutSceneDelegate.self
        return configuration
    }
}

@main
struct EOAApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate
    @Environment(\.scenePhase) var phase

    var body: some Scene {
        WindowGroup {
            ContentView(store: AppRuntime.store).ignoresSafeArea(.all).onOpenURL { url in
                let result = AppRuntime.store.openUrl(url: url.absoluteString)
                print("detect deeplinks: \(url), jump result is \(result)")
            }
        }
        .onChange(of: phase) { _ in
            WidgetCenter.shared.reloadTimelines(ofKind: "TodayCourseWidget")
        }
    }
}

struct ContentView: UIViewControllerRepresentable {
    let store: AppStore

    func makeCoordinator() -> LongShotScreenshotServiceHolder {
        LongShotScreenshotServiceHolder()
    }

    func makeUIViewController(context: Context) -> UIViewController {
        let viewController = store.appController()
        context.coordinator.install(for: viewController)
        return viewController
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {
        // Updates will be handled by Compose
    }

    static func dismantleUIViewController(_ uiViewController: UIViewController, coordinator: LongShotScreenshotServiceHolder) {
        coordinator.uninstall()
    }
}
