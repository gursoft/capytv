import StoreKit
import UIKit
import ComposeApp

/// StoreKit 2 ile Premium: aylık ve yıllık abonelik, ömür boyu tek ödeme.
final class Shop {
    static let ids = ["com.gursoft.capytv.premium.monthly", "com.gursoft.capytv.premium.yearly", "com.gursoft.capytv.premium.lifetime"]
    static let shared = Shop()
    /// -1 henüz bilinmiyor, 0 yok, 1 var
    private(set) var state: Int32 = -1
    private var products: [Product] = []

    private init() {
        // Başka cihazdan, aile onayından ya da yenilemeden gelen işlemler
        Task { for await u in StoreKit.Transaction.updates { if case .verified(let t) = u { await t.finish() }; await self.refresh() } }
        Task { await self.refresh() }
        NotificationCenter.default.addObserver(forName: UIApplication.willEnterForegroundNotification, object: nil, queue: .main) { _ in Task { @MainActor in await Shop.shared.refresh() } }
    }

    @MainActor func refresh() async {
        var on = false
        for await r in StoreKit.Transaction.currentEntitlements {
            if case .verified(let t) = r, Self.ids.contains(t.productID), t.revocationDate == nil { on = true }
        }
        state = on ? 1 : 0
    }

    @MainActor func plans() async -> [Plan] {
        if products.isEmpty { products = (try? await Product.products(for: Self.ids)) ?? [] }
        return products.compactMap { p in Self.ids.firstIndex(of: p.id).map { Plan(id: p.id, kind: Int32($0), price: p.displayPrice) } }
    }

    @MainActor func buy(_ id: String) async -> String {
        guard let p = products.first(where: { $0.id == id }), let r = try? await p.purchase() else { return "error" }
        switch r {
        case .success(let v):
            guard case .verified(let t) = v else { return "error" }
            await t.finish(); await refresh(); return "ok"
        case .pending: return "pending"
        case .userCancelled: return "cancel"
        @unknown default: return "error"
        }
    }

    @MainActor func restore() async -> Bool { try? await AppStore.sync(); await refresh(); return state == 1 }
}
