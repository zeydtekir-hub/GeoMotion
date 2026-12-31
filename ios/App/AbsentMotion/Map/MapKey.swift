import Foundation
import Security

struct MapLink: Equatable {
    let key: String
    let map: String?

    init?(_ text: String) {
        let text = text.trimmingCharacters(in: .whitespacesAndNewlines)
        if let link = URLComponents(string: text), let host = link.host?.lowercased() {
            guard host == "maptiler.com" || host.hasSuffix(".maptiler.com"), let found = link.queryItems?.first(where: { $0.name == "key" })?.value, Self.valid(found) else { return nil }
            let parts = link.path.split(separator: "/").map(String.init)
            key = found
            map = parts.firstIndex(of: "maps").flatMap { $0 + 1 < parts.count ? parts[$0 + 1] : nil }.flatMap { Self.valid($0, from: 1) ? $0 : nil }
        } else {
            guard Self.valid(text) else { return nil }
            key = text
            map = nil
        }
    }

    private static func valid(_ text: String, from shortest: Int = 8) -> Bool {
        (shortest...128).contains(text.count) && text.allSatisfy { $0.isASCII && ($0.isLetter || $0.isNumber || $0 == "-" || $0 == "_") }
    }
}

enum MapKey {
    private static var unsaved: String?
    private static let item: [CFString: Any] = [kSecClass: kSecClassGenericPassword, kSecAttrService: "maptiler", kSecAttrAccount: "key"]

    static func read() -> String? {
        var query = item
        query[kSecReturnData] = true
        var found: CFTypeRef?
        guard SecItemCopyMatching(query as CFDictionary, &found) == errSecSuccess, let data = found as? Data else { return unsaved }
        return String(data: data, encoding: .utf8)
    }

    static func save(_ key: String) -> Bool {
        remove()
        var entry = item
        entry[kSecValueData] = Data(key.utf8)
        entry[kSecAttrAccessible] = kSecAttrAccessibleWhenUnlockedThisDeviceOnly
        let kept = SecItemAdd(entry as CFDictionary, nil) == errSecSuccess
        unsaved = kept ? nil : key
        return kept
    }

    static func remove() {
        SecItemDelete(item as CFDictionary)
        unsaved = nil
    }
}
