@testable import AbsentMotion
import UIKit
import XCTest

final class MapTests: XCTestCase {
    func testAPastedLinkGivesKeyAndMap() {
        let link = MapLink(" https://api.maptiler.com/maps/satellite-v4/style.json?key=abcDEF123456\n")
        XCTAssertEqual(link?.key, "abcDEF123456")
        XCTAssertEqual(link?.map, "satellite-v4")
        XCTAssertEqual(MapLink("abcDEF123456")?.key, "abcDEF123456")
        XCTAssertNil(MapLink("abcDEF123456")?.map)
        XCTAssertNil(MapLink("https://example.com/maps/x/style.json?key=abcDEF123456"))
        XCTAssertNil(MapLink("https://notmaptiler.com/maps/x/style.json?key=abcDEF123456"))
        XCTAssertNil(MapLink("hello world"))
    }

    func testTilesCoverThePictureWithoutGaps() {
        let plan = MapPlan(area: MapArea(x: 0.53, y: 0.34, width: 0.02, height: 0.02 * 16 / 9), width: 1080, height: 1920)
        XCTAssertGreaterThanOrEqual(0.02 * MapPlan.tilePixels * Double(1 << plan.zoom), 1080 * 0.99)
        XCTAssertLessThanOrEqual(plan.tiles.count, 100)
        let covered = plan.tiles.reduce(CGRect.null) { $0.union($1.frame) }
        XCTAssertTrue(covered.contains(CGRect(x: 0, y: 0, width: 1080, height: 1920)))
        XCTAssertEqual(plan.tiles.reduce(0) { $0 + $1.frame.width * $1.frame.height }, covered.width * covered.height, accuracy: 0.5)
    }

    func testTheMapWrapsAroundTheDateLineAndStopsAtThePoles() {
        let wide = MapPlan(area: MapArea(x: 0.9, y: 0.4, width: 0.2, height: 0.2), width: 2000, height: 2000)
        XCTAssertTrue(wide.tiles.contains { $0.column == 0 })
        XCTAssertTrue(wide.tiles.allSatisfy { (0..<(1 << wide.zoom)).contains($0.column) })
        let tall = MapPlan(area: MapArea(x: 0, y: -0.4, width: 1, height: 1.8), width: 1000, height: 1800)
        XCTAssertTrue(tall.tiles.allSatisfy { (0..<(1 << tall.zoom)).contains($0.row) })
    }

    func testTheMapIs1080pUnlessItIsForZooming() {
        let normal = MapPlan.size(sceneWidth: 1080, sceneHeight: 1920, quality: .full), sharp = MapPlan.size(sceneWidth: 1080, sceneHeight: 1920, quality: .zoom)
        XCTAssertEqual(normal.width, 1080)
        XCTAssertEqual(normal.height, 1920)
        XCTAssertEqual(sharp.width, 2304)
        XCTAssertEqual(sharp.height, 4096)
        let small = MapPlan.size(sceneWidth: 1280, sceneHeight: 720, quality: .full), large = MapPlan.size(sceneWidth: 3840, sceneHeight: 2160, quality: .full)
        XCTAssertEqual(small.width, 1920)
        XCTAssertEqual(small.height, 1080)
        XCTAssertEqual(large.width, 1920)
        XCTAssertEqual(large.height, 1080)
        XCTAssertEqual(MapPlan.size(sceneWidth: 8000, sceneHeight: 1000, quality: .full).width, 4096)
    }

    func testTheWholeWorldIsWideAndQhd() {
        let shape = MapPlan.worldShape(sceneWidth: 1080, sceneHeight: 1920), size = MapPlan.size(sceneWidth: shape.width, sceneHeight: shape.height, quality: .quad)
        XCTAssertEqual(size.width, 2560)
        XCTAssertEqual(size.height, 1440)
        let plan = MapPlan(area: .world(ratio: 9.0 / 16), width: size.width, height: size.height)
        XCTAssertEqual(Set(plan.tiles.map(\.column)), Set(0..<(1 << plan.zoom)))
        XCTAssertEqual(plan.tiles.map(\.frame.minX).min(), 0)
        XCTAssertEqual(plan.tiles.map(\.frame.maxX).max(), 2560)
        XCTAssertLessThanOrEqual(plan.tiles.map(\.frame.minY).min() ?? 1, 0)
        XCTAssertGreaterThanOrEqual(plan.tiles.map(\.frame.maxY).max() ?? 0, 1440)
    }

    func testPlacesAreRead() throws {
        let places = try MapService.places(in: Data(#"{"features":[{"id":"a","place_name":"Wien","bbox":[16.1,48.1,16.5,48.3],"center":[16.3,48.2]},{"id":"b","place_name":"Punkt","center":[10,50]}]}"#.utf8))
        XCTAssertEqual(places.map(\.name), ["Wien", "Punkt"])
        XCTAssertEqual(places[0].north, 48.3)
        XCTAssertGreaterThan(places[1].east, places[1].west)
    }

    func testTheCreditIsDrawnAtBothCorners() throws {
        let image = try XCTUnwrap(MapCredit.picture(width: 1080, height: 1920).flatMap { UIImage(data: $0)?.cgImage })
        XCTAssertEqual(image.width, 1080)
        XCTAssertEqual(image.height, 1920)
        var pixels = [UInt8](repeating: 0, count: 1080 * 1920 * 4)
        CGContext(data: &pixels, width: 1080, height: 1920, bitsPerComponent: 8, bytesPerRow: 4320, space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)?.draw(image, in: CGRect(x: 0, y: 0, width: 1080, height: 1920))
        func alpha(_ x: Int, _ y: Int) -> UInt8 { pixels[(y * 1080 + x) * 4 + 3] }
        XCTAssertGreaterThan(alpha(40, 1870), 0)
        XCTAssertGreaterThan(alpha(1040, 1880), 0)
        XCTAssertEqual(alpha(540, 960), 0)
    }
}
