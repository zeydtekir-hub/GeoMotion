import UIKit

struct MapFiles {
    let map: URL
    let credit: URL

    static func write(_ picture: CGImage, credit: Data?) throws -> MapFiles {
        guard let bytes = UIImage(cgImage: picture).jpegData(compressionQuality: 0.95), let credit else { throw CocoaError(.fileWriteUnknown) }
        let folder = FileManager.default.temporaryDirectory, name = UUID().uuidString
        let files = MapFiles(map: folder.appending(path: "map-\(name).jpg"), credit: folder.appending(path: "map-credit-\(name).png"))
        try bytes.write(to: files.map)
        try credit.write(to: files.credit)
        return files
    }

    func remove() {
        try? FileManager.default.removeItem(at: map)
        try? FileManager.default.removeItem(at: credit)
    }
}
