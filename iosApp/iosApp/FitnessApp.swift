import SwiftUI

/// The iOS host app (COMP-2): it only shows the shared Compose app.
@main
struct FitnessApp: SwiftUI.App {
    var body: some Scene {
        WindowGroup {
            ContentView()
                // The shared screens keep clear of the system bars and the keyboard themselves.
                .ignoresSafeArea()
        }
    }
}
