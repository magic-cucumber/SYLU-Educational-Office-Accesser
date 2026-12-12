import platform.UIKit.UIViewController
import top.kagg886.eoa.IosApplication

public class AppStore {
    private val app = IosApplication()

    public fun startSync(reloadWidget: () -> Unit) {
        app.startSync(reloadWidget)
    }

    public fun openUrl(url: String): Boolean = app.openUrl(url)

    public fun appController(): UIViewController = app.appController()
}
