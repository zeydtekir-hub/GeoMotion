import AmApp
import CoreGraphics

struct WorldShapes: @unchecked Sendable {
    static let size = CGSize(width: 2560, height: 1440)

    let fine: [CGPath]
    let coarse: [CGPath]
    let land: CGPath
    let roughLand: CGPath
    private let points: [[CGPoint]]

    init(atlas: WorldAtlas, projection: Int) {
        func read(_ tolerance: Double) -> [[[CGPoint]]] {
            WorldHost.shared.outlines(atlas: atlas, projection: Int32(projection), width: Int32(Self.size.width), height: Int32(Self.size.height), tolerance: tolerance).map { country in
                country.map { ring in (0..<ring.size / 2).map { CGPoint(x: Double(ring.get(index: $0 * 2)), y: Double(ring.get(index: $0 * 2 + 1))) } }
            }
        }
        func path(_ rings: [[CGPoint]]) -> CGPath {
            let path = CGMutablePath()
            for ring in rings {
                path.addLines(between: ring)
                path.closeSubpath()
            }
            return path
        }
        let rough = read(1.5), exact = read(0.3)
        points = rough.map { $0.flatMap { $0 } }
        coarse = rough.map(path)
        fine = exact.map(path)
        roughLand = path(rough.flatMap { $0 })
        land = path(exact.flatMap { $0 })
    }

    func country(at point: CGPoint, reach: CGFloat) -> Int? {
        if let inside = fine.indices.first(where: { fine[$0].boundingBox.contains(point) && fine[$0].contains(point, using: .evenOdd) }) { return inside }
        let near = points.indices.compactMap { index in points[index].map { hypot($0.x - point.x, $0.y - point.y) }.min().map { (index, $0) } }.min { $0.1 < $1.1 }
        return near.flatMap { $0.1 <= reach ? $0.0 : nil }
    }

    func box(_ index: Int) -> CGRect? { fine[index].isEmpty ? nil : fine[index].boundingBox }
}

struct WorldPart: Equatable {
    static let whole = WorldPart(left: 0, top: 0, size: 1)
    static let smallest = 0.02

    var left: Double
    var top: Double
    var size: Double

    func kept() -> WorldPart {
        let size = min(max(size, Self.smallest), 1)
        return WorldPart(left: min(max(left, 0), 1 - size), top: min(max(top, 0), 1 - size), size: size)
    }

    func moved(x: Double, y: Double) -> WorldPart { WorldPart(left: left - x * size, top: top - y * size, size: size).kept() }

    func zoomed(by factor: Double, x: Double, y: Double) -> WorldPart {
        let next = min(max(size / max(factor, 0.01), Self.smallest), 1)
        return WorldPart(left: left + x * (size - next), top: top + y * (size - next), size: next).kept()
    }

    static func around(_ box: CGRect, in frame: CGSize) -> WorldPart {
        let size = min(max(max(box.width / frame.width, box.height / frame.height) * 1.6, 0.05), 1)
        return WorldPart(left: box.midX / frame.width - size / 2, top: box.midY / frame.height - size / 2, size: size).kept()
    }
}
