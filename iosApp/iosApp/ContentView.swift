import App
import SwiftUI
import UIKit

/// The shared app's view controller (app/src/iosMain, MainViewController.kt) as a SwiftUI view.
struct ContentView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
