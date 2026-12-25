import AVFoundation
import AVKit
import LocalAuthentication
import MediaPlayer
import StoreKit
import UIKit
import UniformTypeIdentifiers
import UserNotifications
import ComposeApp

/// Kotlin'deki IosNative arayüzünün Swift uygulaması.
final class NativeBridge: NSObject, IosNative, UIDocumentPickerDelegate {
    static let shared = NativeBridge()
    private var picked: TextCallback?
    private let route = AVRoutePickerView(frame: CGRect(x: -100, y: -100, width: 40, height: 40))
    private let volumeView = MPVolumeView(frame: CGRect(x: -400, y: -400, width: 100, height: 40))

    override init() { super.init(); _ = Downloads.shared; _ = Shop.shared }

    func version() -> String {
        let i = Bundle.main.infoDictionary
        return "\(i?["CFBundleShortVersionString"] as? String ?? "") (\(i?["CFBundleVersion"] as? String ?? ""))"
    }
    func language() -> String { Locale.preferredLanguages.first ?? "en" }

    static func folder(_ base: FileManager.SearchPathDirectory, _ name: String) -> URL {
        var u = FileManager.default.urls(for: base, in: .userDomainMask)[0].appendingPathComponent(name, isDirectory: true)
        try? FileManager.default.createDirectory(at: u, withIntermediateDirectories: true)
        var v = URLResourceValues(); v.isExcludedFromBackup = name == "media"; try? u.setResourceValues(v)
        return u
    }
    func dataFolder() -> String { Self.folder(.applicationSupportDirectory, "capytv").path }
    func mediaFolder() -> String { Self.folder(.applicationSupportDirectory, "media").path }
    func freeBytes() -> Int64 { (try? URL(fileURLWithPath: NSHomeDirectory()).resourceValues(forKeys: [.volumeAvailableCapacityForImportantUsageKey]).volumeAvailableCapacityForImportantUsage) ?? 0 }

    func makePlayer() -> any IosPlayer { DualPlayer() }

    func fullscreen(on: Bool) {
        AppDelegate.orientations = on ? .landscape : .portrait
        Chrome.shared.hidden = on
        guard let scene = Self.scene() else { return }
        scene.requestGeometryUpdate(.iOS(interfaceOrientations: on ? .landscapeRight : .portrait)) { _ in }
        scene.keyWindow?.rootViewController?.setNeedsUpdateOfSupportedInterfaceOrientations()
    }
    func keepAwake(on: Bool) { UIApplication.shared.isIdleTimerDisabled = on }

    func showCast() {
        guard let w = Self.scene()?.keyWindow else { return }
        if route.superview == nil { route.prioritizesVideoDevices = true; w.addSubview(route) }
        (route.subviews.first { $0 is UIButton } as? UIButton)?.sendActions(for: .touchUpInside)
    }
    func systemVolume(delta: Int32) {
        if volumeView.superview == nil { Self.scene()?.keyWindow?.addSubview(volumeView) }
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.05) { [volumeView] in
            guard let s = volumeView.subviews.compactMap({ $0 as? UISlider }).first else { return }
            s.value = min(1, max(0, AVAudioSession.sharedInstance().outputVolume + Float(delta) * 0.0625)); s.sendActions(for: .touchUpInside)
        }
    }
    func brightness(v: Float) -> Float { if v >= 0 { UIScreen.main.brightness = CGFloat(v) }; return Float(UIScreen.main.brightness) }

    static func scene() -> UIWindowScene? { UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first }
    static func top() -> UIViewController? {
        var vc = scene()?.keyWindow?.rootViewController
        while let n = vc?.presentedViewController { vc = n }
        return vc
    }

    // MARK: Dosya seçme
    func pickFile(done: any TextCallback) {
        picked = done
        let vc = UIDocumentPickerViewController(forOpeningContentTypes: [.data, .text, .item], asCopy: true)
        vc.delegate = self
        guard let t = Self.top() else { done.onResult(value: nil); return }
        t.present(vc, animated: true)
    }
    func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) { picked?.onResult(value: nil); picked = nil }
    func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
        defer { picked = nil }
        guard let u = urls.first else { picked?.onResult(value: nil); return }
        let to = URL(fileURLWithPath: dataFolder()).appendingPathComponent(u.lastPathComponent)
        try? FileManager.default.removeItem(at: to)
        let ok = (try? FileManager.default.copyItem(at: u, to: to)) != nil
        picked?.onResult(value: ok ? to.path : nil)
    }

    // MARK: Bildirimler
    func requestNotifications(done: any FlagCallback) {
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound]) { ok, _ in DispatchQueue.main.async { done.onResult(ok: ok) } }
    }
    func schedule(id: Int32, title: String, body: String, at: Int64) {
        let c = UNMutableNotificationContent(); c.title = title; c.body = body; c.sound = .default
        let s = max(1, Double(at) / 1000 - Date().timeIntervalSince1970)
        UNUserNotificationCenter.current().add(UNNotificationRequest(identifier: "\(id)", content: c, trigger: UNTimeIntervalNotificationTrigger(timeInterval: s, repeats: false)))
    }
    func unschedule(id: Int32) { UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: ["\(id)"]) }

    // MARK: İndirme
    func startDownload(id: String, url: String, path: String) { Downloads.shared.start(id, url, (path as NSString).lastPathComponent) }
    func cancelDownload(id: String) { Downloads.shared.cancel(id) }
    func downloads() -> [DownloadState] { Downloads.shared.list() }

    // MARK: Face ID / Touch ID
    func hasBiometrics() -> Bool { LAContext().canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: nil) }
    func biometrics(reason: String, done: any FlagCallback) {
        LAContext().evaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, localizedReason: reason) { ok, _ in DispatchQueue.main.async { done.onResult(ok: ok) } }
    }
    func openUrl(url: String) { if let u = URL(string: url) { UIApplication.shared.open(u) } }
    // MARK: Premium
    func premium() -> Int32 { Shop.shared.state }
    func plans(done: any PlansCallback) { Task { @MainActor in done.onResult(list: await Shop.shared.plans()) } }
    func buy(id: String, done: any TextCallback) { Task { @MainActor in done.onResult(value: await Shop.shared.buy(id)) } }
    func restorePurchases(done: any FlagCallback) { Task { @MainActor in done.onResult(ok: await Shop.shared.restore()) } }
    func goldIcon(on: Bool) {
        let a = UIApplication.shared, name: String? = on ? "AppIconGold" : nil
        guard a.supportsAlternateIcons, a.alternateIconName != name, a.applicationState == .active else { return }
        a.setAlternateIconName(name)
    }
    func manageSubscription() { guard let s = Self.scene() else { return }; Task { @MainActor in try? await AppStore.showManageSubscriptions(in: s) } }

    func share(text: String) {
        guard let t = Self.top() else { return }
        t.present(UIActivityViewController(activityItems: [text], applicationActivities: nil), animated: true)
    }
}

/// Uygulama kapalıyken de süren film indirmeleri
final class Downloads: NSObject, URLSessionDownloadDelegate {
    static let shared = Downloads()
    var finished: (() -> Void)?
    private struct Item { var bytes: Int64 = 0; var total: Int64 = 0; var state: Int32 = 0 }
    private var items: [String: Item] = [:]
    private let lock = NSLock()
    private var session: URLSession!

    override init() {
        super.init()
        for (k, v) in UserDefaults.standard.dictionary(forKey: "downloads_done") as? [String: Int] ?? [:] { items[k] = Item(state: Int32(v)) }
        let c = URLSessionConfiguration.background(withIdentifier: "com.gursoft.capytv.downloads")
        c.httpAdditionalHeaders = ["User-Agent": "CapyTV/1.0"]; c.sessionSendsLaunchEvents = true
        session = URLSession(configuration: c, delegate: self, delegateQueue: nil)
    }
    private func set(_ id: String, _ f: (inout Item) -> Void) {
        lock.lock(); var i = items[id] ?? Item(); f(&i); items[id] = i
        let done = items.filter { $0.value.state != 0 }.mapValues { Int($0.state) }; lock.unlock()
        if i.state != 0 { UserDefaults.standard.set(done, forKey: "downloads_done") }
    }
    func start(_ id: String, _ url: String, _ file: String) {
        guard let u = URL(string: url) else { set(id) { $0.state = 2 }; return }
        lock.lock(); items[id] = Item(); lock.unlock()
        let t = session.downloadTask(with: u); t.taskDescription = id + "\n" + file; t.resume()
    }
    func cancel(_ id: String) {
        lock.lock(); items[id] = nil; let done = items.filter { $0.value.state != 0 }.mapValues { Int($0.state) }; lock.unlock()
        UserDefaults.standard.set(done, forKey: "downloads_done")
        session.getAllTasks { $0.filter { $0.taskDescription?.hasPrefix(id + "\n") == true }.forEach { $0.cancel() } }
    }
    func list() -> [DownloadState] { lock.lock(); defer { lock.unlock() }; return items.map { DownloadState(id: $0.key, bytes: $0.value.bytes, total: $0.value.total, state: $0.value.state) } }
    private func parts(_ t: URLSessionTask) -> (String, String)? { let p = (t.taskDescription ?? "").components(separatedBy: "\n"); return p.count == 2 ? (p[0], p[1]) : nil }

    func urlSession(_ session: URLSession, downloadTask: URLSessionDownloadTask, didWriteData bytesWritten: Int64, totalBytesWritten: Int64, totalBytesExpectedToWrite: Int64) {
        if let (id, _) = parts(downloadTask) { set(id) { $0.bytes = totalBytesWritten; $0.total = totalBytesExpectedToWrite } }
    }
    func urlSession(_ session: URLSession, downloadTask: URLSessionDownloadTask, didFinishDownloadingTo location: URL) {
        guard let (id, file) = parts(downloadTask) else { return }
        let ok = (downloadTask.response as? HTTPURLResponse).map { (200..<300).contains($0.statusCode) } ?? true
        let to = NativeBridge.folder(.applicationSupportDirectory, "media").appendingPathComponent(file)
        try? FileManager.default.removeItem(at: to)
        let moved = ok && (try? FileManager.default.moveItem(at: location, to: to)) != nil
        set(id) { $0.state = moved ? 1 : 2 }
    }
    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: Error?) {
        guard let e = error as NSError?, e.code != NSURLErrorCancelled, let (id, _) = parts(task) else { return }
        set(id) { $0.state = 2 }
    }
    func urlSessionDidFinishEvents(forBackgroundURLSession session: URLSession) { DispatchQueue.main.async { self.finished?(); self.finished = nil } }
}
