import UIKit

struct MapFiles {
    let maps: [URL]
    let credit: URL

    static func write(_ pictures: [CGImage], credit: Data?) throws -> MapFiles {
        guard let credit else { throw CocoaError(.fileWriteUnknown) }
        let folder = FileManager.default.temporaryDirectory, name = UUID().uuidString
        let files = MapFiles(maps: pictures.indices.map { folder.appending(path: "map-\(name)-\($0).jpg") }, credit: folder.appending(path: "map-credit-\(name).png"))
        for (picture, file) in zip(pictures, files.maps) {
            guard let bytes = UIImage(cgImage: picture).jpegData(compressionQuality: 0.95) else { throw CocoaError(.fileWriteUnknown) }
            try bytes.write(to: file)
        }
        try credit.write(to: files.credit)
        return files
    }

    func remove() { (maps + [credit]).forEach { try? FileManager.default.removeItem(at: $0) } }
}
