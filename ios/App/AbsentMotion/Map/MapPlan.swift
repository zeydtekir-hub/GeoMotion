import CoreGraphics
import Foundation

struct MapArea: Equatable {
    var x: Double
    var y: Double
    var width: Double
    var height: Double
}

enum MapQuality: Int, CaseIterable {
    case full, quad, zoom

    var shortSide: Double {
        switch self {
        case .full: 1080
        case .quad: 1440
        case .zoom: .infinity
        }
    }

    var name: Int32 {
        switch self {
        case .full: R.map_sharp_1080
        case .quad: R.map_sharp_qhd
        case .zoom: R.map_sharp_zoom
        }
    }
}

struct MapTile: Equatable {
    let column: Int
    let row: Int
    let frame: CGRect
}

struct MapPlan {
    static let tilePixels = 1024.0
    static let deepest = 22
    static let longestSide = 4096.0

    let zoom: Int
    let width: Int
    let height: Int
    let tiles: [MapTile]

    init(area: MapArea, width: Int, height: Int) {
        let needed = Double(width) / (area.width * Self.tilePixels)
        let zoom = min(max(Int((log2(needed) - 0.01).rounded(.up)), 0), Self.deepest)
        let count = 1 << zoom
        let step = 1 / Double(count)
        func across(_ i: Int) -> Double { ((Double(i) * step - area.x) / area.width * Double(width)).rounded() }
        func down(_ i: Int) -> Double { ((Double(i) * step - area.y) / area.height * Double(height)).rounded() }
        let columns = Int((area.x / step).rounded(.down))..<max(Int(((area.x + area.width) / step).rounded(.up)), Int((area.x / step).rounded(.down)) + 1)
        let top = min(max(Int((area.y / step).rounded(.down)), 0), count - 1)
        let bottom = min(max(Int(((area.y + area.height) / step).rounded(.up)), top + 1), count)
        tiles = (top..<bottom).flatMap { row in
            columns.map { column in
                MapTile(column: ((column % count) + count) % count, row: row,
                    frame: CGRect(x: across(column), y: down(row), width: across(column + 1) - across(column), height: down(row + 1) - down(row)))
            }
        }
        self.zoom = zoom
        self.width = width
        self.height = height
    }

    static func size(sceneWidth: Int, sceneHeight: Int, quality: MapQuality) -> (width: Int, height: Int) {
        let limit = longestSide / Double(max(sceneWidth, sceneHeight, 1))
        let scale = min(quality.shortSide / Double(max(min(sceneWidth, sceneHeight), 1)), limit)
        return (max(Int((Double(sceneWidth) * scale).rounded()), 1), max(Int((Double(sceneHeight) * scale).rounded()), 1))
    }

    static func worldShape(sceneWidth: Int, sceneHeight: Int) -> (width: Int, height: Int) {
        Double(sceneWidth) >= Double(sceneHeight) * 1.5 ? (sceneWidth, sceneHeight) : (16, 9)
    }
}

extension MapArea {
    static func world(ratio: Double) -> MapArea { MapArea(x: 0, y: max(0.6925 - ratio, 0), width: 1, height: ratio) }

    func beginning(reach: Double) -> MapArea {
        let middle = y + height / 2
        let share = min(1, 1 / (width * reach), max(2 * min(middle, 1 - middle), 0.02) / (height * reach))
        return grown(share)
    }

    func grown(_ factor: Double) -> MapArea {
        MapArea(x: x + width * (1 - factor) / 2, y: y + height * (1 - factor) / 2, width: width * factor, height: height * factor)
    }
}
