@testable import AbsentMotion
import AmApp
import UIKit
import MapKit
import SwiftUI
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

    func testTheMoveStartsAtTheChosenViewAndStaysInTheWorld() {
        for (width, height) in [(1080, 1920), (1920, 1080), (1080, 1080)] {
            let ratio = Double(height) / Double(width)
            for part in [0.0005, 0.02, 0.2, 1] {
                for middle in [0.1, 0.35, 0.8] {
                    let area = MapArea(x: 0.5, y: middle - part * ratio / 2, width: part, height: part * ratio)
                    let stages = MapScreen.stages(of: area, sceneWidth: width, sceneHeight: height)
                    XCTAssertEqual(stages.count, 2)
                    for stage in stages {
                        XCTAssertGreaterThanOrEqual(stage.y, -0.0001)
                        XCTAssertLessThanOrEqual(stage.y + stage.height, 1.0001)
                        XCTAssertLessThanOrEqual(stage.width, 1.0001)
                        XCTAssertEqual(stage.x + stage.width / 2, area.x + area.width / 2, accuracy: 0.00001)
                        XCTAssertEqual(stage.y + stage.height / 2, middle, accuracy: 0.00001)
                    }
                    XCTAssertGreaterThan(stages[0].width, stages[1].width)
                    XCTAssertLessThanOrEqual(MapPlan(area: stages[0], width: 2304, height: 4096).tiles.count, 120)
                }
            }
            let area = MapArea(x: 0.55, y: 0.37, width: 0.02, height: 0.02 * ratio), stages = MapScreen.stages(of: area, sceneWidth: width, sceneHeight: height)
            XCTAssertEqual(stages[0].width, 0.02 * Double(MapMove.shared.wide(width: Int32(width), height: Int32(height))), accuracy: 0.00001)
        }
    }

    func testThe3dMapStartsAtTheChosenView() {
        for (width, height) in [(1080, 1920), (1920, 1080), (1080, 1080)] {
            let ratio = Double(height) / Double(width)
            let area = MapArea(x: 0.55, y: 0.37, width: 0.01, height: 0.01 * ratio), flight = MapScreen.flight(of: area)
            XCTAssertEqual(flight.count, 3)
            XCTAssertTrue(zip(flight, flight.dropFirst()).allSatisfy { $0.width > $1.width })
            XCTAssertEqual(flight[0].width, 0.01 * 1.1 / Double(MapTilt.shared.start), accuracy: 0.0001)
            for wide in [0.02, 0.3, 1] {
                for stage in MapScreen.flight(of: MapArea(x: 0.2, y: 0.4 - wide * ratio / 2, width: wide, height: wide * ratio)) {
                    XCTAssertGreaterThanOrEqual(stage.y, -0.0001)
                    XCTAssertLessThanOrEqual(stage.y + stage.height, 1.0001)
                    XCTAssertLessThanOrEqual(stage.width, 1.0001)
                }
            }
        }
    }

    private func ground(_ area: MapArea, _ size: (width: Int, height: Int)) throws -> CGImage {
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        let cell = 0.01, frame = CGSize(width: size.width, height: size.height)
        let image = UIGraphicsImageRenderer(size: frame, format: format).image { context in
            for row in Int(area.y / cell)...Int((area.y + area.height) / cell) {
                for column in Int(area.x / cell)...Int((area.x + area.width) / cell) {
                    let left = (Double(column) * cell - area.x) / area.width * frame.width, top = (Double(row) * cell - area.y) / area.height * frame.height
                    let box = CGRect(x: left, y: top, width: cell / area.width * frame.width, height: cell / area.height * frame.height)
                    UIColor(hue: CGFloat((row * 7 + column * 3) % 12) / 12, saturation: 0.5, brightness: 0.55, alpha: 1).setFill()
                    context.fill(box)
                    UIColor.white.setStroke()
                    UIBezierPath(ovalIn: box.insetBy(dx: box.width * 0.2, dy: box.height * 0.2)).stroke()
                    ("\(column)·\(row)" as NSString).draw(at: CGPoint(x: box.midX - box.width * 0.18, y: box.midY - box.width * 0.08), withAttributes: [.font: UIFont.boldSystemFont(ofSize: box.width * 0.13), .foregroundColor: UIColor.white])
                }
            }
        }
        return try XCTUnwrap(image.cgImage)
    }

    @MainActor
    func testTheMovingMapIsShownByTheEngine() async throws {
        let app = try XCTUnwrap(IosHost.shared.state)
        let id = app.store.create(scene: AmApp.Scene.companion.parse(xml: "<scene width=\"1080\" height=\"1440\" fps=\"60\" totalTime=\"3000\"></scene>"))
        try await app.open(id: id)
        let editor = try XCTUnwrap(app.editor), host = EditorHost(state: editor)
        let area = MapArea(x: 0.5, y: 0.35, width: 0.03, height: 0.04)
        let size = MapPlan.size(sceneWidth: 1080, sceneHeight: 1440, quality: .zoom)
        let pictures = try MapScreen.stages(of: area, sceneWidth: 1080, sceneHeight: 1440).map { try ground($0, size) }
        let files = try MapFiles.write(pictures, credit: MapCredit.picture(width: 1080, height: 1440))
        let added = await withCheckedContinuation { done in
            MapHost.shared.add(state: editor, scope: host.scope, maps: files.maps.map(\.path), credit: files.credit.path, label: "Map", bpm: 87, lands: nil) { done.resume(returning: $0.boolValue) }
        }
        XCTAssertTrue(added)
        XCTAssertEqual(editor.scene.layers.count, 4)
        XCTAssertEqual(editor.scene.layers.first?.kind, "nullobj")
        for frame in [0, 3, 30, 41, 60, 82, 120, 150, 164] {
            editor.frame = Int32(frame)
            try await photograph(world: "move-\(frame)")
        }
        try await app.close()
        app.store.delete(id: id, aiDir: nil, keep: false)
    }

    @MainActor
    func testThe3dMapCarriesCountriesWithTheirFlags() async throws {
        let app = try XCTUnwrap(IosHost.shared.state)
        let id = app.store.create(scene: AmApp.Scene.companion.parse(xml: "<scene width=\"1080\" height=\"1440\" fps=\"60\" totalTime=\"5000\"></scene>"))
        defer { app.store.delete(id: id, aiDir: nil, keep: false) }
        try await app.open(id: id)
        let editor = try XCTUnwrap(app.editor), host = EditorHost(state: editor)
        let atlas = try await WorldHost.shared.atlas(year: 0)
        let countries = try ["AT", "TR"].map { code in try XCTUnwrap(atlas.countries.first { $0.code == code }) }
        let flags = try countries.map { try XCTUnwrap(FlagHost.shared.key(country: $0)) }
        let box = try XCTUnwrap(MapHost.shared.bounds(countries: [countries[0]])).map(\.doubleValue)
        let corner = MKMapPoint(CLLocationCoordinate2D(latitude: box[3], longitude: box[0])), far = MKMapPoint(CLLocationCoordinate2D(latitude: box[1], longitude: box[2]))
        let width = (far.x - corner.x) / MKMapSize.world.width, height = width * 1440 / 1080, middle = (corner.y + far.y) / 2 / MKMapSize.world.height
        let areas = MapScreen.flight(of: MapArea(x: corner.x / MKMapSize.world.width, y: middle - height / 2, width: width, height: height))
        let size = MapPlan.size(sceneWidth: 1080, sceneHeight: 1440, quality: .zoom)
        let files = try MapFiles.write(areas.map { try ground($0, size) }, credit: MapCredit.picture(width: 1080, height: 1440))
        let wish = MapLandWish(atlas: atlas, countries: countries, flags: flags, x: areas[0].x, y: areas[0].y, width: areas[0].width, height: areas[0].height)
        let added = await withCheckedContinuation { done in
            MapHost.shared.add(state: editor, scope: host.scope, maps: files.maps.map(\.path), credit: files.credit.path, label: "Map", bpm: 99, lands: wish) { done.resume(returning: $0.boolValue) }
        }
        XCTAssertTrue(added)
        let map = try XCTUnwrap(editor.scene.layers.first { $0.label == "Map" }), lands = editor.scene.layers.filter { $0.node.get(attr: "parent") == "\(map.id)" }
        XCTAssertEqual(lands.count, 2)
        for land in lands { XCTAssertEqual(editor.scene.layers.filter { $0.node.get(attr: "parent") == "\(land.id)" && $0.node.get(attr: "flag") == "true" }.count, 1) }
        for frame in [0, 74, 144] {
            editor.frame = Int32(frame)
            try await photograph(world: "lands-\(frame)")
        }
        editor.undo()
        XCTAssertTrue(editor.scene.layers.isEmpty)
        try await app.close()
    }

    @MainActor
    func testCountriesAreChosenOnTheMapScreen() async throws {
        let atlas = try await WorldHost.shared.atlas(year: 0)
        let countries = try ["AT", "TR"].map { code in try XCTUnwrap(atlas.countries.first { $0.code == code }) }
        let overlays = countries.map(MapLandOverlay.init)
        XCTAssertTrue(overlays.allSatisfy { !$0.polygons.isEmpty })
        XCTAssertTrue(overlays[0].boundingMapRect.contains(MKMapPoint(CLLocationCoordinate2D(latitude: 47.5, longitude: 14))))
        let app = try XCTUnwrap(IosHost.shared.state), stored = MapKey.read()
        let id = app.store.create(scene: AmApp.Scene.companion.parse(xml: "<scene width=\"1080\" height=\"1920\" fps=\"60\" totalTime=\"3000\"></scene>"))
        defer {
            app.store.delete(id: id, aiDir: nil, keep: false)
            if stored == nil { MapKey.remove() }
        }
        if stored == nil { _ = MapKey.save("layout-check") }
        try await app.open(id: id)
        try XCTUnwrap(app.editor).mapOpen = true
        try await photograph(world: "lands-screen")
        let flag: (WorldCountry) -> String? = { FlagHost.shared.key(country: $0) }
        let page = UIHostingController(rootView: ZStack {
            Am.TopBar.ignoresSafeArea()
            MapLandsRow(chosen: countries, suggested: nil, flag: flag, open: {}, add: { _ in }, change: { _ in }, remove: { _ in }).frame(maxHeight: .infinity, alignment: .top)
            MapLandsSheet(atlas: atlas, chosen: countries, flag: flag, toggle: { _ in }, close: {})
        })
        page.modalPresentationStyle = .fullScreen
        let root = try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { ($0 as? UIWindowScene)?.keyWindow?.rootViewController }.first)
        root.present(page, animated: false)
        try await photograph(world: "lands-sheet")
        page.dismiss(animated: false)
        try XCTUnwrap(app.editor).mapOpen = false
        try await app.close()
    }
}
