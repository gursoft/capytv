import SwiftUI
import UIKit
import ComposeApp

final class AppDelegate: NSObject, UIApplicationDelegate {
    static var orientations: UIInterfaceOrientationMask = .portrait
    func application(_ application: UIApplication, supportedInterfaceOrientationsFor window: UIWindow?) -> UIInterfaceOrientationMask { Self.orientations }
    func application(_ application: UIApplication, handleEventsForBackgroundURLSession identifier: String, completionHandler: @escaping () -> Void) { Downloads.shared.finished = completionHandler }
}

final class Chrome: ObservableObject { static let shared = Chrome(); @Published var hidden = false }

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        IosPlatformKt.MainViewController(native: NativeBridge.shared, demo: ProcessInfo.processInfo.environment["CAPY_SCREEN"] ?? "")
    }
    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}

@main
struct iOSApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var delegate
    @StateObject private var chrome = Chrome.shared
    var body: some Scene {
        WindowGroup { ComposeView().ignoresSafeArea(.all).statusBarHidden(chrome.hidden).persistentSystemOverlays(chrome.hidden ? .hidden : .automatic).preferredColorScheme(.dark) }
    }
}
