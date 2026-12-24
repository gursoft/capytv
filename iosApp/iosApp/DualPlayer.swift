import AVFoundation
import AVKit
import MediaPlayer
import MobileVLCKit
import UIKit
import ComposeApp

/// Görüntü, en son istenen yüzeye taşınır (küçük önizleme, dikey oynatıcı, tam ekran).
final class Surface: UIView {
    weak var content: UIView? { didSet { oldValue?.removeFromSuperview(); if let c = content { c.frame = bounds; c.autoresizingMask = [.flexibleWidth, .flexibleHeight]; addSubview(c) } } }
    override init(frame: CGRect) { super.init(frame: frame); backgroundColor = .black; clipsToBounds = true; isUserInteractionEnabled = false }
    required init?(coder: NSCoder) { fatalError() }
    override func layoutSubviews() { super.layoutSubviews(); if content?.superview === self { content?.frame = bounds } }
}
final class LayerView: UIView {
    override class var layerClass: AnyClass { AVPlayerLayer.self }
    var video: AVPlayerLayer { layer as! AVPlayerLayer }
}

/// HLS ve MP4 için AVPlayer (AirPlay, pencere içinde pencere), diğer her şey için VLC.
final class DualPlayer: NSObject, IosPlayer, AVPictureInPictureControllerDelegate {
    private var av: AVPlayer?
    private var vlc: VLCMediaPlayer?
    private let avView = LayerView(), vlcView = UIView()
    private weak var current: Surface?
    private var pipCtl: AVPictureInPictureController?
    private var request: PlayRequest?
    /// Küçük pencere: elle mi açıldı, açılıyor mu, dönüş mü istendi, biz mi kapattık
    private var byHand = false, opening = false, restoring = false, closing = false, autoOn = true, airOn = false, event: Int32 = 0
    private var pipOn: Bool { opening || pipCtl?.isPictureInPictureActive == true }
    private var ended = false, wanted = false, startAt: Int64 = 0, tag = 0
    private var speed: Float = 1, level: Float = 1, fillOn = false, size: Int32 = 1, color: Int32 = 0xFFFFFF
    private var audible: AVMediaSelectionGroup?, legible: AVMediaSelectionGroup?
    private var began = Date()
    private static weak var remote: DualPlayer?

    override init() {
        super.init()
        let nc = NotificationCenter.default
        nc.addObserver(self, selector: #selector(background), name: UIApplication.didEnterBackgroundNotification, object: nil)
        nc.addObserver(self, selector: #selector(foreground), name: UIApplication.willEnterForegroundNotification, object: nil)
        nc.addObserver(self, selector: #selector(finished(_:)), name: AVPlayerItem.didPlayToEndTimeNotification, object: nil)
    }
    deinit { NotificationCenter.default.removeObserver(self) }

    func surface() -> UIView { let s = Surface(frame: .zero); current = s; attach(); return s }
    private func attach() { current?.content = av != nil ? avView : vlc != nil ? vlcView : nil }

    // MARK: Açma
    func load(r: PlayRequest) {
        let path = r.url.components(separatedBy: "?")[0].lowercased()
        let native = ["m3u8", "mp4", "m4v", "mov", "mp3", "m4a", "aac"].contains((path as NSString).pathExtension)
        // Küçük pencere açıkken sıradaki yayın aynı pencerede sürer
        if !(native && r.main && pipOn && av != nil) { stop() }
        request = r; autoOn = r.autoPip; startAt = r.startMs; ended = false; wanted = true; began = Date(); level = r.muted ? 0 : 1; tag += 1
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .moviePlayback); try? AVAudioSession.sharedInstance().setActive(true)
        if native { openAV(r) } else { openVLC(r) }
        if r.main { Self.remote = self; commands() }
    }
    private func url(_ s: String) -> URL? { s.hasPrefix("/") ? URL(fileURLWithPath: s) : (URL(string: s) ?? s.addingPercentEncoding(withAllowedCharacters: .urlFragmentAllowed).flatMap { URL(string: $0) }) }

    private func openAV(_ r: PlayRequest) {
        guard let u = url(r.url) else { openVLC(r); return }
        let asset = AVURLAsset(url: u, options: ["AVURLAssetHTTPHeaderFieldsKey": ["User-Agent": "CapyTV/1.0"]])
        let item = AVPlayerItem(asset: asset); let p = av ?? AVPlayer()
        p.replaceCurrentItem(with: item); audible = nil; legible = nil
        p.volume = level; p.allowsExternalPlayback = airOn; p.usesExternalPlaybackWhileExternalScreenIsActive = airOn
        av = p; avView.video.player = p; avView.video.videoGravity = fillOn ? .resizeAspectFill : .resizeAspect; attach(); style()
        if r.main, pipCtl == nil, AVPictureInPictureController.isPictureInPictureSupported() { pipCtl = AVPictureInPictureController(playerLayer: avView.video); pipCtl?.delegate = self }
        pipCtl?.canStartPictureInPictureAutomaticallyFromInline = autoOn; pipCtl?.requiresLinearPlayback = r.live
        if startAt > 0 { p.seek(to: CMTime(value: startAt, timescale: 1000)) }
        p.play()
        let t = tag
        Task { @MainActor [weak self] in
            let a = try? await asset.loadMediaSelectionGroup(for: .audible); let l = try? await asset.loadMediaSelectionGroup(for: .legible)
            if self?.tag == t { self?.audible = a ?? nil; self?.legible = l ?? nil }
        }
    }
    private func closeAV() { pipCtl?.delegate = nil; if pipCtl?.isPictureInPictureActive == true { pipCtl?.stopPictureInPicture() }; pipCtl = nil; opening = false; byHand = false; event = 0; av?.pause(); av?.replaceCurrentItem(with: nil); avView.video.player = nil; av = nil; audible = nil; legible = nil }

    private func openVLC(_ r: PlayRequest) {
        guard let u = url(r.url) else { return }
        closeAV()
        let p = VLCMediaPlayer(); let m = VLCMedia(url: u)
        for o in [":network-caching=1500", ":http-user-agent=CapyTV/1.0", ":http-reconnect", ":freetype-rel-fontsize=\([20, 16, 12][Int(size)])", ":freetype-color=\(color)"] { m.addOption(o) }
        if startAt > 0 { m.addOption(":start-time=\(Double(startAt) / 1000)") }
        vlcView.backgroundColor = .black; p.drawable = vlcView; p.media = m; vlc = p; attach(); p.play()
        applyFill()
    }

    // MARK: Denetim
    func play() { wanted = true; av?.playImmediately(atRate: speed); vlc?.play() }
    func pause() { wanted = false; av?.pause(); if vlc?.canPause == true { vlc?.pause() } }
    func seek(ms: Int64) {
        ended = false
        av?.seek(to: CMTime(value: ms, timescale: 1000), toleranceBefore: .init(value: 1, timescale: 2), toleranceAfter: .init(value: 1, timescale: 2))
        vlc?.time = VLCTime(int: Int32(clamping: ms))
    }
    func rate(v: Float) { speed = v; if let p = av, p.rate != 0 { p.rate = v }; vlc?.rate = v }
    func volume(v: Float) { level = v; av?.volume = v; vlc?.audio?.volume = Int32(v * 100) }
    func selectAudio(id: Int32) {
        if let g = audible, g.options.indices.contains(Int(id)) { av?.currentItem?.select(g.options[Int(id)], in: g) }
        vlc?.currentAudioTrackIndex = id
    }
    func selectSub(id: Int32) {
        if let g = legible { av?.currentItem?.select(g.options.indices.contains(Int(id)) ? g.options[Int(id)] : nil, in: g) }
        vlc?.currentVideoSubTitleIndex = id
    }
    func addSubtitle(path: String) {
        // AVPlayer dışarıdan altyazı almaz: aynı yerden VLC ile sürdürülür
        if av != nil, let r = request { startAt = snap().pos; openVLC(r) }
        DispatchQueue.main.asyncAfter(deadline: .now() + 1.5) { [weak self] in self?.vlc?.addPlaybackSlave(URL(fileURLWithPath: path), type: .subtitle, enforce: true) }
    }
    func subStyle(size: Int32, color: Int32) { self.size = size; self.color = color; style() }
    private func style() {
        let c = [1.0, Double((color >> 16) & 255) / 255, Double((color >> 8) & 255) / 255, Double(color & 255) / 255]
        av?.currentItem?.textStyleRules = [AVTextStyleRule(textMarkupAttributes: [kCMTextMarkupAttribute_ForegroundColorARGB as String: c, kCMTextMarkupAttribute_RelativeFontSize as String: [70, 100, 140][Int(size)]])].compactMap { $0 }
    }
    func subDelay(ms: Int64) { vlc?.currentVideoSubTitleDelay = Int(ms * 1000) }
    func fill(on: Bool) { fillOn = on; avView.video.videoGravity = on ? .resizeAspectFill : .resizeAspect; applyFill() }
    private func applyFill() {
        guard let p = vlc else { return }
        let b = vlcView.bounds.size; let v = p.videoSize
        p.scaleFactor = fillOn && v.width > 0 && v.height > 0 && b.width > 0 ? Float(max(b.width / v.width, b.height / v.height) * UIScreen.main.scale) : 0
    }
    // MARK: Küçük pencere
    func pip() -> Bool {
        guard let c = pipCtl, c.isPictureInPicturePossible else { return false }
        byHand = true; c.startPictureInPicture(); return true
    }
    func pipAuto(on: Bool) { autoOn = on; pipCtl?.canStartPictureInPictureAutomaticallyFromInline = on }
    func airplay(on: Bool) { airOn = on; av?.allowsExternalPlayback = on; av?.usesExternalPlaybackWhileExternalScreenIsActive = on }
    func pipEvent() -> Int32 { defer { event = 0 }; return event }
    func pictureInPictureControllerWillStartPictureInPicture(_ c: AVPictureInPictureController) { opening = true }
    func pictureInPictureControllerDidStartPictureInPicture(_ c: AVPictureInPictureController) { opening = false }
    func pictureInPictureController(_ c: AVPictureInPictureController, failedToStartPictureInPictureWithError error: Error) { opening = false; byHand = false }
    func pictureInPictureController(_ c: AVPictureInPictureController, restoreUserInterfaceForPictureInPictureStopWithCompletionHandler done: @escaping (Bool) -> Void) { restoring = true; event = 1; done(true) }
    func pictureInPictureControllerDidStopPictureInPicture(_ c: AVPictureInPictureController) {
        if !restoring && !closing { event = 2; wanted = false }
        restoring = false; closing = false; opening = false; byHand = false
    }
    func stop() { closeAV(); if let p = vlc { p.drawable = nil; p.stop() }; vlc = nil; wanted = false; attach(); if Self.remote === self { MPNowPlayingInfoCenter.default().nowPlayingInfo = nil } }
    func dispose() { stop(); request = nil }

    @objc private func finished(_ n: Notification) { if let i = n.object as? AVPlayerItem, i === av?.currentItem { ended = true } }
    @objc private func background() {
        guard let p = av else { if request?.background != true { pause() }; return }
        // Küçük pencere uygulama arka plana geçtikten az sonra açılabilir: görüntüyü hemen ayırma
        let was = p.timeControlStatus != .paused
        let mayOpen = autoOn && was && pipCtl?.isPictureInPicturePossible == true
        if mayOpen { DispatchQueue.main.asyncAfter(deadline: .now() + 0.9) { [weak self] in self?.leave(was) } } else { leave(was) }
    }
    private func leave(_ was: Bool) {
        guard UIApplication.shared.applicationState == .background, let p = av, !pipOn, !p.isExternalPlaybackActive else { return }
        if request?.background == true { avView.video.player = nil; if was { p.playImmediately(atRate: speed) } } else { pause() }
    }
    @objc private func foreground() {
        guard let p = av else { return }
        if avView.video.player == nil { avView.video.player = p }
        // Uygulamadan çıkınca kendiliğinden açılan pencere, dönünce yerine oturur
        if pipCtl?.isPictureInPictureActive == true && !byHand { closing = true; pipCtl?.stopPictureInPicture() }
    }

    // MARK: Durum
    func snap() -> PlayerSnap {
        if let p = av, let i = p.currentItem {
            let failed = i.status == .failed || (i.status != .readyToPlay && Date().timeIntervalSince(began) > 15)
            if failed, let r = request, !r.url.hasPrefix("/") || i.status == .failed { startAt = r.live ? 0 : max(startAt, ms(p.currentTime())); openVLC(r); began = Date(); return empty(true, "VLC") }
            let pos = ms(p.currentTime()); let d = r2(i.duration); let log = i.accessLog()?.events.last
            let buf = i.loadedTimeRanges.map { $0.timeRangeValue }.map { ms($0.end) }.max() ?? 0
            let a = tracks(audible), l = tracks(legible); let sel = i.currentMediaSelection
            nowPlaying(pos, d, p.rate)
            return PlayerSnap(playing: p.timeControlStatus == .playing, buffering: wanted && p.timeControlStatus == .waitingToPlayAtSpecifiedRate, ended: ended, error: "", pos: pos, dur: request?.live == true ? 0 : d,
                width: Int32(i.presentationSize.width), height: Int32(i.presentationSize.height), fps: i.tracks.map { $0.currentVideoFrameRate }.max() ?? 0, bitrate: Int64(max(0, log?.observedBitrate ?? 0)),
                dropped: Int32(max(0, log?.numberOfDroppedVideoFrames ?? 0)), bufferMs: max(0, buf - pos), engine: "AVPlayer", audio: a, audioSel: index(sel, audible), subs: l, subSel: index(sel, legible), external: p.isExternalPlaybackActive, pip: pipCtl?.isPictureInPictureActive == true)
        }
        if let p = vlc {
            let st = p.state; let d = Int64(p.media?.length.intValue ?? 0); let pos = Int64(p.time.intValue)
            if st == .ended && !ended { ended = request?.live != true }
            let err = st == .error || (st == .ended && request?.live == true) ? "vlc" : ""
            let v = p.videoSize; if fillOn { applyFill() }; if level != 1 { p.audio?.volume = Int32(level * 100) }
            let s = p.media?.statistics
            nowPlaying(pos, d, p.isPlaying ? speed : 0)
            return PlayerSnap(playing: p.isPlaying && pos > 0, buffering: wanted && err.isEmpty && !ended && (!p.isPlaying || pos == 0), ended: ended, error: err, pos: pos, dur: request?.live == true ? 0 : d,
                width: Int32(v.width), height: Int32(v.height), fps: 0, bitrate: Int64(max(0, (s?.inputBitrate ?? 0) * 8_000_000)), dropped: s?.lostPictures ?? 0, bufferMs: 0, engine: "VLC",
                audio: pairs(p.audioTrackIndexes, p.audioTrackNames), audioSel: p.currentAudioTrackIndex, subs: pairs(p.videoSubTitlesIndexes, p.videoSubTitlesNames), subSel: p.currentVideoSubTitleIndex, external: false, pip: false)
        }
        return empty(false, "")
    }
    private func empty(_ b: Bool, _ e: String) -> PlayerSnap { PlayerSnap(playing: false, buffering: b, ended: false, error: "", pos: 0, dur: 0, width: 0, height: 0, fps: 0, bitrate: 0, dropped: 0, bufferMs: 0, engine: e, audio: [], audioSel: -1, subs: [], subSel: -1, external: false, pip: false) }
    private func ms(_ t: CMTime) -> Int64 { t.isNumeric ? Int64(t.seconds * 1000) : 0 }
    private func r2(_ t: CMTime) -> Int64 { t.isNumeric ? ms(t) : 0 }
    private func tracks(_ g: AVMediaSelectionGroup?) -> [Track] { (g?.options ?? []).enumerated().map { Track(id: Int32($0.offset), name: $0.element.displayName) } }
    private func index(_ s: AVMediaSelection, _ g: AVMediaSelectionGroup?) -> Int32 { guard let g, let o = s.selectedMediaOption(in: g), let k = g.options.firstIndex(of: o) else { return -1 }; return Int32(k) }
    private func pairs(_ i: [Any]?, _ n: [Any]?) -> [Track] { zip(i ?? [], n ?? []).compactMap { a, b in guard let k = (a as? NSNumber)?.int32Value, k >= 0 else { return nil }; return Track(id: k, name: b as? String ?? "\(k)") } }

    // MARK: Kilit ekranı
    private func commands() {
        let c = MPRemoteCommandCenter.shared()
        for x in [c.playCommand, c.pauseCommand, c.togglePlayPauseCommand, c.skipBackwardCommand, c.skipForwardCommand, c.changePlaybackPositionCommand] { x.removeTarget(nil) }
        c.playCommand.addTarget { _ in Self.remote?.play(); return .success }
        c.pauseCommand.addTarget { _ in Self.remote?.pause(); return .success }
        c.togglePlayPauseCommand.addTarget { _ in guard let r = Self.remote else { return .commandFailed }; if r.wanted { r.pause() } else { r.play() }; return .success }
        let live = request?.live == true
        c.skipBackwardCommand.preferredIntervals = [10]; c.skipForwardCommand.preferredIntervals = [30]
        c.skipBackwardCommand.isEnabled = !live; c.skipForwardCommand.isEnabled = !live; c.changePlaybackPositionCommand.isEnabled = !live
        c.skipBackwardCommand.addTarget { _ in guard let r = Self.remote else { return .commandFailed }; r.seek(ms: max(0, r.snap().pos - 10_000)); return .success }
        c.skipForwardCommand.addTarget { _ in guard let r = Self.remote else { return .commandFailed }; r.seek(ms: r.snap().pos + 30_000); return .success }
        c.changePlaybackPositionCommand.addTarget { e in guard let r = Self.remote, let e = e as? MPChangePlaybackPositionCommandEvent else { return .commandFailed }; r.seek(ms: Int64(e.positionTime * 1000)); return .success }
    }
    private func nowPlaying(_ pos: Int64, _ d: Int64, _ rate: Float) {
        guard Self.remote === self, let r = request else { return }
        MPNowPlayingInfoCenter.default().nowPlayingInfo = [MPMediaItemPropertyTitle: r.title, MPMediaItemPropertyArtist: r.subtitle, MPNowPlayingInfoPropertyIsLiveStream: r.live,
            MPMediaItemPropertyPlaybackDuration: Double(d) / 1000, MPNowPlayingInfoPropertyElapsedPlaybackTime: Double(pos) / 1000, MPNowPlayingInfoPropertyPlaybackRate: rate]
    }
}
