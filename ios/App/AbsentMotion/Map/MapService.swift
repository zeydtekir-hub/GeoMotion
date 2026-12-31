import Foundation
import UIKit

enum MapFault: Error {
    case key, limit, style, network

    var text: Int32 {
        switch self {
        case .key: R.map_err_key
        case .limit: R.map_err_limit
        case .style: R.map_err_style
        case .network: R.map_err_network
        }
    }

    init?(status: Int) {
        switch status {
        case 200..<300: return nil
        case 401, 403: self = .key
        case 429: self = .limit
        case 400, 404: self = .style
        default: self = .network
        }
    }
}

struct MapPlace: Identifiable, Equatable {
    let id: String
    let name: String
    let west: Double
    let south: Double
    let east: Double
    let north: Double
}

struct MapService {
    let key: String

    private static let session: URLSession = {
        let setup = URLSessionConfiguration.ephemeral
        setup.urlCache = URLCache(memoryCapacity: 64 << 20, diskCapacity: 0)
        setup.timeoutIntervalForRequest = 30
        return URLSession(configuration: setup)
    }()

    func tile(map: String, zoom: Int, column: Int, row: Int, small: Bool = false) -> URL? {
        address(["maps", map] + (small ? ["256"] : []) + ["\(zoom)", "\(column)", "\(row)@2x.jpg"])
    }

    func data(_ url: URL?) async throws -> Data {
        guard let url else { throw MapFault.style }
        do {
            let (data, answer) = try await Self.session.data(from: url)
            if let fault = MapFault(status: (answer as? HTTPURLResponse)?.statusCode ?? 0) { throw fault }
            return data
        } catch let fault as MapFault {
            throw fault
        } catch {
            try Task.checkCancellation()
            throw MapFault.network
        }
    }

    func check(map: String) async throws { _ = try await data(tile(map: map, zoom: 0, column: 0, row: 0)) }

    func places(_ text: String, language: String) async throws -> [MapPlace] {
        try Self.places(in: await data(address(["geocoding", text + ".json"], [URLQueryItem(name: "language", value: language), URLQueryItem(name: "limit", value: "5")])))
    }

    static func places(in data: Data) throws -> [MapPlace] {
        guard let answer = try? JSONDecoder().decode(Answer.self, from: data) else { throw MapFault.network }
        return answer.features.compactMap { found in
            if let box = found.bbox, box.count == 4 { return MapPlace(id: found.id, name: found.place_name, west: box[0], south: box[1], east: box[2], north: box[3]) }
            guard let at = found.center, at.count == 2 else { return nil }
            return MapPlace(id: found.id, name: found.place_name, west: at[0] - 0.005, south: at[1] - 0.005, east: at[0] + 0.005, north: at[1] + 0.005)
        }
    }

    func picture(map: String, plan: MapPlan, progress: @escaping @Sendable (Double) -> Void) async throws -> CGImage {
        guard let canvas = CGContext(data: nil, width: plan.width, height: plan.height, bitsPerComponent: 8, bytesPerRow: 0, space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.noneSkipLast.rawValue) else { throw MapFault.network }
        canvas.interpolationQuality = .high
        let tiles = plan.tiles
        try await withThrowingTaskGroup(of: (Int, Data).self) { group in
            func load(_ i: Int) async throws -> (Int, Data) { (i, try await data(tile(map: map, zoom: plan.zoom, column: tiles[i].column, row: tiles[i].row))) }
            var started = min(6, tiles.count), done = 0
            for i in 0..<started { group.addTask { try await load(i) } }
            for try await (i, bytes) in group {
                guard let image = UIImage(data: bytes)?.cgImage else { throw MapFault.network }
                let frame = tiles[i].frame
                canvas.draw(image, in: CGRect(x: frame.minX, y: CGFloat(plan.height) - frame.maxY, width: frame.width, height: frame.height))
                done += 1
                progress(Double(done) / Double(tiles.count))
                if started < tiles.count {
                    let i = started
                    group.addTask { try await load(i) }
                    started += 1
                }
            }
        }
        guard let picture = canvas.makeImage() else { throw MapFault.network }
        return picture
    }

    private func address(_ path: [String], _ query: [URLQueryItem] = []) -> URL? {
        var allowed = CharacterSet.urlPathAllowed
        allowed.remove("/")
        let parts = path.compactMap { $0.addingPercentEncoding(withAllowedCharacters: allowed) }
        guard parts.count == path.count else { return nil }
        var link = URLComponents()
        link.scheme = "https"
        link.host = "api.maptiler.com"
        link.percentEncodedPath = "/" + parts.joined(separator: "/")
        link.queryItems = query + [URLQueryItem(name: "key", value: key)]
        return link.url
    }

    private struct Answer: Decodable { let features: [Found] }

    private struct Found: Decodable {
        let id: String
        let place_name: String
        let bbox: [Double]?
        let center: [Double]?
    }
}
