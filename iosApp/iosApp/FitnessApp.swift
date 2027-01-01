import App
import SwiftUI
import UIKit

/// The notification delegate is set when the app starts, so that a tap on the rest alert that starts the app reaches it.
final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        RestAlertHostKt.installRestAlertDelegate()
        return true
    }
}

/// The iOS host app (COMP-2): it only shows the shared Compose app.
@main
struct FitnessApp: SwiftUI.App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate

    var body: some Scene {
        WindowGroup {
            ContentView()
                // The shared screens keep clear of the system bars and the keyboard themselves.
                .ignoresSafeArea()
        }
    }
}
